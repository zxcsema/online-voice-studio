package voice.worker.messaging

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import voice.contracts.production.BUILD_COMPLETED_PERCENT
import voice.contracts.production.BuildSnapshot
import voice.contracts.production.MAX_RUNNING_BUILD_PERCENT
import voice.contracts.production.MEDIA_COMMANDS
import voice.contracts.production.MEDIA_EVENTS
import voice.contracts.production.MEDIA_SCHEMA_VERSION
import voice.contracts.production.MediaCommand
import voice.contracts.production.MediaCommandType
import voice.contracts.production.MediaEvent
import voice.contracts.production.MediaEventType
import voice.contracts.production.RenderResult
import voice.media.api.MediaContentTypes
import voice.media.api.ObjectStore
import voice.media.api.StorageFullException
import voice.worker.ffmpeg.FFMPEG
import voice.worker.ffmpeg.FFMPEG_LOG_FILENAME
import voice.worker.ffmpeg.FfmpegEncoding
import voice.worker.ffmpeg.MILLIS_DECIMAL_PLACES
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val RENDER_TIMEOUT_MINUTES = 10L
private const val MAX_FAILURE_REASON_LENGTH = 350
private const val MAX_FFMPEG_LOG_LENGTH = 1_200
private const val FILTER_THREADS = 2
private const val PROGRESS_REPORT_INTERVAL_SECONDS = 1
private const val PROGRESS_STEP_PERCENT = 5
private const val RENDER_AUDIO_BITRATE = "160k"
private const val MIX_LIMITER_LEVEL = 0.95
private const val PROGRESS_TIME_PREFIX = "out_time_us="
private const val RENDERS_PREFIX = "renders"
private const val CANCELLATIONS_PREFIX = "cancelled"

@Component
class RenderWorker(
    private val storage: ObjectStore,
    private val mapper: ObjectMapper,
    private val kafka: KafkaTemplate<String, String>,
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val processes = ConcurrentHashMap<UUID, Process>()
    private class EventDeliveryFailed(cause: Exception) : RuntimeException(cause)

    @KafkaListener(topics = [MEDIA_COMMANDS], groupId = RENDER_CANCELLATIONS_GROUP)
    fun cancel(payload: String) {
        val command = mapper.readValue(payload, MediaCommand::class.java)
        if (command.schemaVersion != MEDIA_SCHEMA_VERSION || command.type != MediaCommandType.CANCEL_BUILD) return
        processes[command.jobId]?.destroyForcibly()
        val marker = Files.createTempFile("studio-cancel-", ".txt")
        try {
            Files.writeString(marker, command.jobId.toString())
            storage.store(cancelKey(command.jobId), marker, MediaContentTypes.PLAIN_TEXT)
            processes[command.jobId]?.destroyForcibly()
        } finally {
            Files.deleteIfExists(marker)
        }
    }

    @KafkaListener(topics = [MEDIA_COMMANDS], groupId = RENDER_GROUP)
    fun consume(payload: String) {
        val command = mapper.readValue(payload, MediaCommand::class.java)
        if (command.schemaVersion != MEDIA_SCHEMA_VERSION || command.type != MediaCommandType.BUILD_REQUESTED) return
        val snapshot = requireNotNull(command.snapshot)
        val id = command.jobId
        if (cancelled(id)) return

        val key = "$RENDERS_PREFIX/$id.mp4"
        val duration = snapshot.endMs - snapshot.startMs
        val saved = storage.size(key)
        if (saved != null) {
            publish(command, MediaEventType.BUILD_READY, result = RenderResult(key, saved, duration))
            return
        }

        publish(command, MediaEventType.BUILD_PROGRESS, progress = 0)
        val dir = Files.createTempDirectory("studio-render-")
        try {
            val output = dir.resolve("result.mp4")
            try {
                render(command, snapshot, dir, output)
            } catch (failure: EventDeliveryFailed) {
                throw failure
            } catch (failure: Exception) {
                if (!cancelled(id)) {
                    logger.warn("FFmpeg job {} failed", id, failure)
                    val reason = failure.message?.take(MAX_FAILURE_REASON_LENGTH) ?: "Ошибка обработки медиа"
                    publish(command, MediaEventType.BUILD_FAILED, reason = reason)
                }
                return
            }
            if (cancelled(id)) return
            storage.store(key, output, MediaContentTypes.MP4)
            publish(command, MediaEventType.BUILD_READY, result = RenderResult(key, Files.size(output), duration))
        } catch (failure: StorageFullException) {
            logger.warn("Не удалось сохранить сборку {}. {}", id, failure.message)
            publish(command, MediaEventType.BUILD_FAILED, reason = failure.message)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun render(command: MediaCommand, snapshot: BuildSnapshot, dir: Path, output: Path) {
        val source = dir.resolve("source")
        storage.download(snapshot.sourceKey, source)
        val paths = mutableMapOf<String, Path>()

        val arguments = mutableListOf(
            FFMPEG, "-nostdin", "-v", "error",
            "-stats_period", PROGRESS_REPORT_INTERVAL_SECONDS.toString(), "-progress", "pipe:1",
            "-filter_complex_threads", FILTER_THREADS.toString(),
            "-ss", seconds(snapshot.startMs), "-i", source.toString(),
        )

        val filters = mutableListOf<String>()
        for ((index, track) in snapshot.tracks.withIndex()) {
            val path = paths.getOrPut(track.objectKey) {
                dir.resolve("track-$index").also { storage.download(track.objectKey, it) }
            }
            arguments.addAll(listOf("-i", path.toString()))
            filters.add(
                "[${index + 1}:a:0]atrim=start=${seconds(track.trimStartMs)}:end=${seconds(track.trimEndMs)}," +
                    "asetpts=PTS-STARTPTS,aresample=${FfmpegEncoding.AUDIO_SAMPLE_RATE}," +
                    "aformat=channel_layouts=${FfmpegEncoding.AUDIO_CHANNEL_LAYOUT}," +
                    "volume=${track.gain},adelay=${track.offsetMs}:all=1[a$index]",
            )
        }
        val duration = snapshot.endMs - snapshot.startMs
        if (filters.isEmpty()) {
            arguments.addAll(
                listOf("-f", "lavfi", "-i", FfmpegEncoding.SILENCE_SOURCE, "-map", "0:v:0", "-map", "1:a:0"),
            )
        } else {
            val sources = snapshot.tracks.indices.joinToString("") { "[a$it]" }
            filters.add(
                "${sources}amix=inputs=${snapshot.tracks.size}:normalize=0," +
                    "alimiter=limit=$MIX_LIMITER_LEVEL,apad[audio]",
            )
            arguments.addAll(listOf("-filter_complex", filters.joinToString(";"), "-map", "0:v:0", "-map", "[audio]"))
        }
        arguments.addAll(
            listOf("-t", seconds(duration), "-map_metadata", "-1") +
                FfmpegEncoding.videoArguments + FfmpegEncoding.audioArguments +
                listOf("-b:a", RENDER_AUDIO_BITRATE, "-movflags", "+faststart", output.toString()),
        )

        val stderr = dir.resolve(FFMPEG_LOG_FILENAME)
        val process = ProcessBuilder(arguments).redirectError(stderr.toFile()).start()
        processes[command.jobId] = process
        val timedOut = AtomicBoolean(false)
        val watchdog = Thread.ofVirtual().start {
            if (!process.waitFor(RENDER_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                timedOut.set(true)
                process.destroyForcibly()
            }
        }
        try {
            if (cancelled(command.jobId)) process.destroyForcibly()
            val microsPerPercent = TimeUnit.MILLISECONDS.toMicros(duration) / BUILD_COMPLETED_PERCENT
            var previous = 0
            process.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith(PROGRESS_TIME_PREFIX)) continue
                    val processedUs = line.removePrefix(PROGRESS_TIME_PREFIX).toLongOrNull() ?: continue
                    val progress = (processedUs / microsPerPercent).toInt().coerceIn(0, MAX_RUNNING_BUILD_PERCENT)
                    if (progress >= previous + PROGRESS_STEP_PERCENT) {
                        publish(command, MediaEventType.BUILD_PROGRESS, progress = progress)
                        previous = progress
                    }
                }
            }
            if (timedOut.get()) error("Истекло время обработки FFmpeg")
            if (process.waitFor() != 0) {
                logger.warn("FFmpeg {}: {}", command.jobId, Files.readString(stderr).take(MAX_FFMPEG_LOG_LENGTH))
                error("FFmpeg не смог собрать ролик. Проверьте исходник и дорожки")
            }
        } finally {
            watchdog.interrupt()
            if (process.isAlive) process.destroyForcibly()
            processes.remove(command.jobId, process)
        }
    }

    private fun publish(
        command: MediaCommand,
        type: MediaEventType,
        progress: Int? = null,
        result: RenderResult? = null,
        reason: String? = null,
    ) {
        val event = MediaEvent(UUID.randomUUID(), command.correlationId, command.jobId, type, progress, result, reason)
        try {
            kafka.send(
                MEDIA_EVENTS,
                command.jobId.toString(),
                mapper.writeValueAsString(event),
            ).get(KAFKA_PUBLISH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (failure: Exception) {
            throw EventDeliveryFailed(failure)
        }
    }

    private fun cancelKey(id: UUID) = "$CANCELLATIONS_PREFIX/$id"
    private fun cancelled(id: UUID) = storage.size(cancelKey(id)) != null
    private fun seconds(ms: Long) = BigDecimal.valueOf(ms, MILLIS_DECIMAL_PLACES).toPlainString()
}

package voice.worker.messaging

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import voice.contracts.contests.HLS_COMMANDS
import voice.contracts.contests.HLS_EVENTS
import voice.contracts.contests.HlsPrepared
import voice.contracts.contests.PremierePhase
import voice.contracts.contests.PrepareHls
import voice.contracts.contests.PreparedSegments
import voice.contracts.contests.hlsSegmentKey
import voice.media.api.MediaContentTypes
import voice.media.api.ObjectStore
import voice.worker.ffmpeg.FFMPEG
import voice.worker.ffmpeg.FFMPEG_LOG_FILENAME
import voice.worker.ffmpeg.FfmpegEncoding
import voice.worker.ffmpeg.MILLIS_DECIMAL_PLACES
import java.math.BigDecimal
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

private const val INTRO_COLOR = "0x162133"
private const val BUFFER_COLOR = "0x101827"
private const val RATING_COLOR = "0x253047"
private const val HLS_SEGMENT_SECONDS = 2
private const val HLS_KEYFRAME_INTERVAL = FfmpegEncoding.FRAME_RATE * HLS_SEGMENT_SECONDS
private const val FILTER_THREADS = 1
private const val ENCODE_TIMEOUT_MINUTES = 5L
private const val MAX_FFMPEG_LOG_LENGTH = 500
private const val MANIFEST_FILENAME = "index.m3u8"
private const val PREPARATION_FILENAME = "prepared.json"
private const val HLS_SEGMENT_FILENAME_PATTERN = "%d.ts"
private const val SEGMENT_DURATION_PREFIX = "#EXTINF:"

@Component
internal class HlsWorker(
    private val storage: ObjectStore,
    private val kafka: KafkaTemplate<String, String>,
    private val mapper: ObjectMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @KafkaListener(topics = [HLS_COMMANDS], groupId = HLS_WORKER_GROUP)
    fun prepare(payload: String) {
        val command = mapper.readValue(payload, PrepareHls::class.java)
        val dir = Files.createTempDirectory("studio-hls-")
        try {
            val result = try {
                prepare(command, dir)
            } catch (failure: EncodingFailed) {
                logger.warn("Не удалось подготовить работу {} к HLS: {}", command.versionId, failure.message)
                HlsPrepared(command.attempt, command.premiereId, command.versionId, error = "Не удалось подготовить HLS")
            }

            kafka.send(HLS_EVENTS, command.premiereId.toString(), mapper.writeValueAsString(result))
                .get(KAFKA_PUBLISH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    private fun prepare(command: PrepareHls, dir: Path): HlsPrepared {
        val key = "hls/${command.attempt}/$PREPARATION_FILENAME"
        val marker = dir.resolve(PREPARATION_FILENAME)
        if (storage.size(key) != null) {
            storage.download(key, marker)
            return mapper.readValue(marker.toFile(), HlsPrepared::class.java)
        }

        val source = dir.resolve("work.mp4")
        storage.download(command.sourceKey, source)
        val phases = listOfNotNull(
            slate(INTRO_COLOR, command.introSeconds)?.let { PremierePhase.INTRO to it },
            PremierePhase.VIDEO to listOf("-i", source.toString()),
            slate(BUFFER_COLOR, command.bufferSeconds)?.let { PremierePhase.BUFFER to it },
            slate(RATING_COLOR, command.ratingSeconds)?.let { PremierePhase.RATING to it },
        )
        val segments = phases.map { (phase, input) ->
            encode(command, phase, input, Files.createDirectory(dir.resolve(phase.name)))
        }

        val result = HlsPrepared(command.attempt, command.premiereId, command.versionId, segments)
        mapper.writeValue(marker.toFile(), result)
        storage.store(key, marker, MediaContentTypes.JSON)
        return result
    }

    private fun slate(color: String, seconds: Int): List<String>? {
        if (seconds == 0) return null
        return listOf(
            "-f", "lavfi", "-i", FfmpegEncoding.slateSource(color),
            "-f", "lavfi", "-i", FfmpegEncoding.SILENCE_SOURCE,
            "-t", seconds.toString(),
        )
    }

    private fun encode(
        command: PrepareHls,
        phase: PremierePhase,
        input: List<String>,
        dir: Path,
    ): PreparedSegments {
        val keyframeInterval = HLS_KEYFRAME_INTERVAL.toString()
        val audioStream = if (phase == PremierePhase.VIDEO) "0:a:0" else "1:a:0"
        val arguments = listOf(FFMPEG, "-nostdin", "-y", "-v", "error", "-filter_threads", FILTER_THREADS.toString()) +
            input + listOf("-map", "0:v:0", "-map", audioStream) +
            FfmpegEncoding.videoArguments +
            listOf("-g", keyframeInterval, "-keyint_min", keyframeInterval, "-sc_threshold", "0") +
            FfmpegEncoding.audioArguments + listOf(
                "-f", "hls",
                "-hls_time", HLS_SEGMENT_SECONDS.toString(),
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_filename", HLS_SEGMENT_FILENAME_PATTERN,
                MANIFEST_FILENAME,
            )
        val log = dir.resolve(FFMPEG_LOG_FILENAME)
        val process = ProcessBuilder(arguments).directory(dir.toFile())
            .redirectError(log.toFile()).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            if (!process.waitFor(ENCODE_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                throw EncodingFailed("Истекло время обработки FFmpeg")
            }
            if (process.exitValue() != 0) throw EncodingFailed(Files.readString(log).take(MAX_FFMPEG_LOG_LENGTH))
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }

        val durations = Files.readAllLines(dir.resolve(MANIFEST_FILENAME))
            .filter { it.startsWith(SEGMENT_DURATION_PREFIX) }
            .map { line ->
                val seconds = BigDecimal(line.removePrefix(SEGMENT_DURATION_PREFIX).substringBefore(','))
                seconds.movePointRight(MILLIS_DECIMAL_PLACES).toLong()
            }
        if (durations.isEmpty() || durations.any { it <= 0 }) throw EncodingFailed("Пустой плейлист")

        durations.indices.forEach { index ->
            val key = hlsSegmentKey(command.attempt, phase, index)
            storage.store(key, dir.resolve("$index.ts"), MediaContentTypes.MPEG_TS)
        }
        return PreparedSegments(phase, durations)
    }

    private class EncodingFailed(message: String) : RuntimeException(message)
}

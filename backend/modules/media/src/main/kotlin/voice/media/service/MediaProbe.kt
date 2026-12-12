package voice.media.service

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Component
import voice.contracts.web.invalid
import voice.media.api.MediaContentTypes
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

private const val FORMAT = "format"
private const val FORMAT_NAME = "format_name"
private const val DURATION = "duration"
private const val STREAMS = "streams"
private const val CODEC_TYPE = "codec_type"
private const val CODEC_NAME = "codec_name"
private const val DISPOSITION = "disposition"
private const val ATTACHED_PICTURE = "attached_pic"
private const val PACKET_PTS = "pts_time"
private const val PACKET_DURATION = "duration_time"

private const val MP4_CONTAINER = "mp4"
private const val WEBM_CONTAINER = "webm"
private const val WAV_CONTAINER = "wav"
private const val FLAC_CONTAINER = "flac"
private const val MP3_CONTAINER = "mp3"
private const val OGG_CONTAINER = "ogg"
private const val H264_CODEC = "h264"
private const val OPUS_CODEC = "opus"
private val WEBM_VIDEO_CODECS = setOf("vp8", "vp9")

private const val FFPROBE_TIMEOUT_SECONDS = 20L
private const val ALLOWED_INPUT_PROTOCOLS = "file,pipe"
private const val MILLISECONDS_PER_SECOND = 1_000

@Component
internal class MediaProbe(private val mapper: ObjectMapper) {
    private enum class Stream(val probeType: String, val selector: String) {
        // Uppercase V excludes attached artwork from packet selection.
        VIDEO("video", "V:0"),
        AUDIO("audio", "a:0"),
    }

    fun inspect(path: Path, video: Boolean): Pair<String, Long> {
        val fields = "$FORMAT=$FORMAT_NAME,$DURATION:" +
            "stream=$CODEC_NAME,$CODEC_TYPE:stream_disposition=$ATTACHED_PICTURE"
        val probe = probe(path, listOf("-show_entries", fields, "-of", "json")) {
            Files.newInputStream(it).use(mapper::readTree)
        }
        val format = probe.path(FORMAT)
        val containers = format.path(FORMAT_NAME).asText().split(',')
        val streams = probe.path(STREAMS)
        val videoCodec = codec(streams, Stream.VIDEO)
        val audioCodec = codec(streams, Stream.AUDIO)

        val contentType = if (video) {
            when {
                MP4_CONTAINER in containers && videoCodec == H264_CODEC -> MediaContentTypes.MP4
                WEBM_CONTAINER in containers && videoCodec in WEBM_VIDEO_CODECS -> MediaContentTypes.VIDEO_WEBM
                else -> invalid("Поддерживаются MP4 (H.264) и WebM (VP8/VP9)")
            }
        } else {
            if (audioCodec == null || videoCodec != null) invalid("Загрузите аудио без видео")
            when {
                WAV_CONTAINER in containers -> MediaContentTypes.WAV
                FLAC_CONTAINER in containers -> MediaContentTypes.FLAC
                MP3_CONTAINER in containers -> MediaContentTypes.MP3
                OGG_CONTAINER in containers && audioCodec == OPUS_CODEC -> MediaContentTypes.OGG
                WEBM_CONTAINER in containers && audioCodec == OPUS_CODEC -> MediaContentTypes.AUDIO_WEBM
                else -> invalid("Поддерживаются WAV, FLAC, MP3, Ogg и WebM с Opus")
            }
        }

        val seconds = format.path(DURATION).asDouble()
        val stream = if (video) Stream.VIDEO else Stream.AUDIO
        val duration = if (seconds > 0) seconds else packetDuration(path, stream)
        if (!duration.isFinite() || duration <= 0) invalid("Не удалось определить длительность")
        return contentType to ceil(duration * MILLISECONDS_PER_SECOND).toLong()
    }

    private fun codec(streams: JsonNode, stream: Stream): String? {
        val matching = streams.firstOrNull {
            it.path(CODEC_TYPE).asText() == stream.probeType &&
                !it.path(DISPOSITION).path(ATTACHED_PICTURE).asBoolean()
        }

        return matching?.path(CODEC_NAME)?.asText()
    }

    // MediaRecorder can produce valid WebM with no duration in the container header.
    private fun packetDuration(path: Path, stream: Stream): Double = probe(
        path,
        listOf(
            "-select_streams", stream.selector,
            "-show_entries", "packet=$PACKET_PTS,$PACKET_DURATION",
            "-of", "csv=p=0",
        ),
    ) {
        Files.lines(it).use { lines ->
            lines.mapToDouble { line ->
                val timestamp = line.substringBefore(',').toDoubleOrNull() ?: 0.0
                val packetLength = line.substringAfter(',', "").substringBefore(',').toDoubleOrNull() ?: 0.0
                timestamp + packetLength
            }.max().orElse(0.0)
        }
    }

    private fun <T> probe(path: Path, arguments: List<String>, read: (Path) -> T): T {
        val output = Files.createTempFile("studio-probe-", ".txt")
        try {
            val process = ProcessBuilder(
                listOf("ffprobe", "-v", "error", "-protocol_whitelist", ALLOWED_INPUT_PROTOCOLS) +
                    arguments + path.toString(),
            ).redirectOutput(output.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start()
            val finished = process.waitFor(FFPROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            if (!finished || process.exitValue() != 0) invalid("Файл не удалось прочитать")
            return read(output)
        } finally {
            Files.deleteIfExists(output)
        }
    }
}

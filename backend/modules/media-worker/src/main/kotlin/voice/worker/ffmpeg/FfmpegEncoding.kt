package voice.worker.ffmpeg

internal const val FFMPEG = "ffmpeg"
internal const val FFMPEG_LOG_FILENAME = "ffmpeg.log"
internal const val MILLIS_DECIMAL_PLACES = 3

internal object FfmpegEncoding {
    private const val FRAME_WIDTH = 1280
    private const val FRAME_HEIGHT = 720
    private const val VIDEO_THREADS = 2
    private const val YUV420_ALIGNMENT = 2
    private const val CHANNELS = 2
    const val AUDIO_CHANNEL_LAYOUT = "stereo"

    const val FRAME_RATE = 25
    const val AUDIO_SAMPLE_RATE = 48_000
    const val SILENCE_SOURCE = "anullsrc=r=$AUDIO_SAMPLE_RATE:cl=$AUDIO_CHANNEL_LAYOUT"

    private const val SCALE = "scale=$FRAME_WIDTH:$FRAME_HEIGHT"
    private const val FIT_FRAME = "force_original_aspect_ratio=decrease:force_divisible_by=$YUV420_ALIGNMENT"
    private const val PAD_FRAME = "pad=$FRAME_WIDTH:$FRAME_HEIGHT:(ow-iw)/2:(oh-ih)/2,setsar=1"

    val videoArguments = listOf(
        "-vf", "$SCALE:$FIT_FRAME,$PAD_FRAME",
        "-r", FRAME_RATE.toString(),
        "-c:v", "libx264",
        "-threads:v", VIDEO_THREADS.toString(),
        "-preset", "veryfast",
        "-pix_fmt", "yuv420p",
    )

    val audioArguments = listOf(
        "-c:a", "aac",
        "-ar", AUDIO_SAMPLE_RATE.toString(),
        "-ac", CHANNELS.toString(),
    )

    fun slateSource(color: String) = "color=c=$color:s=${FRAME_WIDTH}x$FRAME_HEIGHT:r=$FRAME_RATE"
}

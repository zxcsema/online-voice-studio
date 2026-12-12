package voice.worker.messaging

internal const val KAFKA_PUBLISH_TIMEOUT_SECONDS = 10L
internal const val KAFKA_RETRY_DELAY_MS = 2_000L

internal const val RENDER_GROUP = "studio-render"
internal const val RENDER_CANCELLATIONS_GROUP = "studio-render-cancellations"
internal const val HLS_WORKER_GROUP = "studio-hls-worker"

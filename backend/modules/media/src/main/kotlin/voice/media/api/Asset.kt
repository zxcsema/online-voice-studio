package voice.media.api

import java.util.UUID

data class Asset(
    val id: UUID,
    val objectKey: String,
    val contentType: String,
    val sizeBytes: Long,
    val durationMs: Long,
)

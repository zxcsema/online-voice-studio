package voice.contracts.media

import java.util.UUID

data class MediaLink(val id: UUID, val durationMs: Long, val url: String)

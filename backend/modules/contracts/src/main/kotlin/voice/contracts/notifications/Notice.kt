package voice.contracts.notifications

import java.time.OffsetDateTime
import java.util.UUID

data class Notice(
    val id: UUID,
    val message: String,
    val target: String,
    val createdAt: OffsetDateTime,
    val readAt: OffsetDateTime?,
)

data class NoticePage(val items: List<Notice>, val hasNext: Boolean)

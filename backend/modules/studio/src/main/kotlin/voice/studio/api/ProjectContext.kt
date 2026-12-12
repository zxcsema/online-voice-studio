package voice.studio.api

import java.util.UUID
import java.time.OffsetDateTime

data class ProjectContext(
    val id: UUID,
    val title: String,
    val description: String,
    val ownerSubject: String,
    val sourceId: UUID?,
    val contestId: UUID?,
    val excludedSubject: String?,
    val revision: Long,
    val publishedAt: OffsetDateTime?,
)

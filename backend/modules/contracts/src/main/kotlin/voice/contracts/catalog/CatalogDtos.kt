package voice.contracts.catalog

import com.fasterxml.jackson.annotation.JsonInclude
import jakarta.validation.constraints.*
import voice.contracts.media.MediaLink
import voice.contracts.studio.Credit
import java.time.OffsetDateTime
import java.util.UUID

data class ReleaseInput(
    val buildId: UUID,
    @field:NotBlank @field:Size(max = 200) val title: String,
    @field:Size(max = 5000) val description: String = "",
)

data class ReleaseSummary(
    val id: UUID,
    val sourceId: UUID,
    val title: String,
    val description: String,
    val visible: Boolean,
    val createdAt: OffsetDateTime,
    @get:JsonInclude(JsonInclude.Include.NON_NULL) val buildId: UUID? = null,
    val reissuedAt: OffsetDateTime? = null,
)

data class CommentInput(
    @field:NotBlank @field:Size(max = 2000) val body: String,
    @field:PositiveOrZero val timeMs: Long? = null,
    val parentId: UUID? = null,
    val videoId: UUID? = null,
)

data class ReleaseComment(
    val id: UUID,
    val author: String,
    val username: String?,
    val body: String,
    val timeMs: Long?,
    val createdAt: OffsetDateTime,
    val parentId: UUID?,
    val previousVersion: Boolean,
)

data class ReleaseDetail(
    val release: ReleaseSummary,
    val video: MediaLink,
    val credits: List<Credit>,
    val comments: List<ReleaseComment>,
    val versions: List<ReleaseSummary>,
)

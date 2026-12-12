package voice.contracts.contests

import jakarta.validation.Valid
import jakarta.validation.constraints.*
import voice.contracts.media.MediaLink
import voice.contracts.studio.Credit
import java.time.OffsetDateTime
import java.util.UUID

data class ContestInput(
    @field:NotBlank @field:Size(max = 200) val title: String,
    @field:NotBlank @field:Size(max = 5000) val rules: String,
    val deadline: OffsetDateTime,
    val premiereAt: OffsetDateTime,
)

data class PremiereDate(val premiereAt: OffsetDateTime)

data class ContestSummary(
    val id: UUID,
    val title: String,
    val rules: String,
    val deadline: OffsetDateTime,
    val premiereAt: OffsetDateTime,
    val status: String,
    val accepting: Boolean,
)

data class ContestDetails(val contest: ContestSummary, val source: MediaLink, val program: List<ProgramItem>)
data class EntryInput(val projectId: UUID, val buildId: UUID, @field:NotBlank @field:Size(max = 200) val title: String)
data class EntryDecision(val admit: Boolean, @field:Size(max = 2000) val note: String = "")
data class EntryVersion(
    val id: UUID,
    val entryId: UUID,
    val projectId: UUID,
    val buildId: UUID,
    val version: Int,
    val current: Boolean,
    val withdrawn: Boolean,
    val title: String,
    val status: String,
    val note: String?,
    val decidedBy: String?,
    val decidedAt: OffsetDateTime?,
    val submittedAt: OffsetDateTime,
    val credits: List<Credit>,
    val video: MediaLink,
)

data class ProgramSlot(
    val versionId: UUID,
    @field:Min(1) @field:Max(300) val introSeconds: Int = 5,
    @field:Min(0) @field:Max(300) val bufferSeconds: Int = 20,
    @field:Min(1) @field:Max(300) val ratingSeconds: Int = 45,
)

data class ProgramInput(
    @field:Size(min = 2, max = 100) @field:Valid val slots: List<ProgramSlot>,
    val approve: Boolean = false,
)

data class ProgramItem(
    val sequenceNo: Int,
    val versionId: UUID,
    val title: String,
    val introSeconds: Int,
    val bufferSeconds: Int,
    val ratingSeconds: Int,
    val durationMs: Long,
)

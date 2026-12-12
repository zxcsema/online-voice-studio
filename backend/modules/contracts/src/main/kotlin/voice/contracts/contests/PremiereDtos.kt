package voice.contracts.contests

import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import voice.contracts.media.MediaLink
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

enum class PremiereStatus { WAITING, RUNNING, PAUSED, FINISHED, CANCELLED }
enum class PremierePhase { INTRO, VIDEO, BUFFER, RATING }
enum class PremiereAction { START, PAUSE, RESUME, CANCEL, RETRY_PREPARATION }
enum class PremiereCommandStatus { PENDING, APPLIED, REJECTED }

data class PremiereCommandInput(val action: PremiereAction)

data class PremiereCommandView(
    val id: UUID,
    val status: PremiereCommandStatus,
    val message: String?,
)

data class PremiereWork(
    val position: Int,
    val versionId: UUID,
    val title: String,
)

data class RatingWindow(
    val id: UUID,
    val opensAt: Instant,
    val closesAt: Instant?,
)

data class PremiereState(
    val id: UUID,
    val status: PremiereStatus,
    val revision: Long,
    val premiereAt: Instant,
    val serverTime: Instant,
    val ready: Int,
    val total: Int,
    val failed: Int,
    val phase: PremierePhase?,
    val work: PremiereWork?,
    val elapsedMs: Long,
    val phaseEndsAt: Instant?,
    val remainingMs: Long?,
    val window: RatingWindow?,
    val playlist: String?,
)

data class VoteInput(
    @field:Min(1) @field:Max(5) @field:Digits(integer = 1, fraction = 0) val actingScore: BigDecimal = BigDecimal.ZERO,
    @field:Min(1) @field:Max(5) @field:Digits(integer = 1, fraction = 0) val timingScore: BigDecimal = BigDecimal.ZERO,
    @field:Min(1) @field:Max(5) @field:Digits(integer = 1, fraction = 0) val soundScore: BigDecimal = BigDecimal.ZERO,
)

data class PremiereResult(
    val versionId: UUID,
    val title: String,
    val rank: Int?,
    val votes: Long,
    val acting: BigDecimal?,
    val timing: BigDecimal?,
    val sound: BigDecimal?,
    val average: BigDecimal?,
    val video: MediaLink,
)

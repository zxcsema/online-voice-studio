package voice.contracts.production

import jakarta.validation.Valid
import jakarta.validation.constraints.*
import voice.contracts.media.MediaLink
import java.time.OffsetDateTime
import java.util.UUID

const val MAX_MIX_TRACKS = 200
const val MAX_BUILD_REVIEW_NOTE_LENGTH = 2000

data class TrackSettings(
    val trackId: UUID,
    @field:PositiveOrZero val offsetMs: Long,
    @field:DecimalMin("0") @field:DecimalMax("4") val gain: Double = 1.0,
    @field:PositiveOrZero val trimStartMs: Long = 0,
    @field:Positive val trimEndMs: Long? = null,
)
data class MixInput(@field:Valid @field:Size(max = MAX_MIX_TRACKS) val tracks: List<TrackSettings>)
data class MixTrack(
    val id: UUID,
    val name: String,
    val audio: MediaLink,
    val settings: TrackSettings,
    val extra: Boolean,
)
data class Mix(val version: Int, val tracks: List<MixTrack>)

data class BuildInput(val sceneId: UUID? = null, val retryId: UUID? = null)
data class BuildDecision(val approve: Boolean, @field:Size(max = MAX_BUILD_REVIEW_NOTE_LENGTH) val note: String = "")
data class BuildView(
    val id: UUID,
    val projectId: UUID,
    val status: BuildStatus,
    val progress: Int,
    val revision: Long,
    val preview: Boolean,
    val current: Boolean,
    val decision: BuildReviewDecision?,
    val note: String?,
    val error: String?,
    val result: MediaLink?,
    val createdAt: OffsetDateTime,
    val requestedByEngineer: Boolean,
)

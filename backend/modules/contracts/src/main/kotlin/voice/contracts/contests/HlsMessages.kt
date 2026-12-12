package voice.contracts.contests

import java.util.UUID

const val HLS_COMMANDS = "hls.commands.v1"
const val HLS_EVENTS = "hls.events.v1"

data class PrepareHls(
    val attempt: UUID,
    val premiereId: UUID,
    val versionId: UUID,
    val sourceKey: String,
    val introSeconds: Int,
    val bufferSeconds: Int,
    val ratingSeconds: Int,
)

data class PreparedSegments(val phase: PremierePhase, val durationsMs: List<Long>)

data class HlsPrepared(
    val attempt: UUID,
    val premiereId: UUID,
    val versionId: UUID,
    val segments: List<PreparedSegments>? = null,
    val error: String? = null,
)

fun hlsSegmentKey(attempt: UUID, phase: PremierePhase, index: Int) = "hls/$attempt/${phase.name}/$index.ts"

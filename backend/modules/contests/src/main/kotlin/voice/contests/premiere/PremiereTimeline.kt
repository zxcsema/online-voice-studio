package voice.contests.premiere

import voice.contracts.contests.PremierePhase
import voice.contracts.contests.PremiereWork

internal data class TimelinePhase(
    val work: PremiereWork,
    val phase: PremierePhase,
    val startMs: Long,
    val endMs: Long,
)

internal data class TimelineSegment(
    val key: String,
    val startMs: Long,
    val durationMs: Long,
    val discontinuitiesBefore: Int,
    val discontinuity: Boolean,
)

internal data class PremiereTimeline(val phases: List<TimelinePhase>, val segments: List<TimelineSegment>) {
    val durationMs: Long get() = phases.last().endMs

    fun phaseAt(position: Long): Int {
        val index = phases.binarySearch { it.startMs.compareTo(position) }
        return if (index >= 0) index else -index - 2
    }

    fun segmentAt(position: Long): Int {
        val index = segments.binarySearch { it.startMs.compareTo(position) }
        return if (index >= 0) index else -index - 2
    }
}

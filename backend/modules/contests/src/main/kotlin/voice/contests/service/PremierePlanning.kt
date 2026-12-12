package voice.contests.service

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import voice.contests.entity.PremierePreparation
import voice.contests.entity.PremiereWindow
import voice.contests.premiere.PremiereTimeline
import voice.contests.premiere.TimelinePhase
import voice.contests.premiere.TimelineSegment
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.PremierePreparationRepository
import voice.contests.repository.PremiereWindowRepository
import voice.contracts.contests.PremiereWork
import voice.contracts.contests.PreparedSegments
import voice.contracts.contests.hlsSegmentKey
import java.time.Instant
import java.util.UUID

@Service
internal class PremierePlanning(
    private val programs: ContestProgramRepository,
    private val preparations: PremierePreparationRepository,
    private val windows: PremiereWindowRepository,
    private val mapper: ObjectMapper,
) {
    fun initialize(id: UUID, now: Instant) {
        if (preparations.findAllByPremiereId(id).isNotEmpty()) return
        val slots = programs.list(id)
        preparations.saveAll(slots.map { PremierePreparation(it.versionId, id, now) })
        windows.saveAll(slots.map { PremiereWindow(it.versionId, id) })
    }

    fun timeline(id: UUID): PremiereTimeline? {
        val jobs = preparations.findAllByPremiereId(id)
        if (jobs.size < 2 || jobs.any { it.status != "READY" }) return null

        val prepared = jobs.associateBy { it.versionId }
        val phases = mutableListOf<TimelinePhase>()
        val segments = mutableListOf<TimelineSegment>()
        var elapsedMs = 0L

        for (slot in programs.list(id)) {
            val job = prepared[slot.versionId] ?: return null
            val work = PremiereWork(slot.sequenceNo, slot.versionId, slot.title)
            val manifest = mapper.readValue(
                checkNotNull(job.manifest),
                object : TypeReference<List<PreparedSegments>>() {},
            )
            for (part in manifest) {
                val phaseStart = elapsedMs
                part.durationsMs.forEachIndexed { index, duration ->
                    val boundary = phases.isNotEmpty() && index == 0
                    segments.add(
                        TimelineSegment(
                            hlsSegmentKey(job.attempt, part.phase, index),
                            elapsedMs,
                            duration,
                            phases.size - if (boundary) 1 else 0,
                            boundary,
                        ),
                    )
                    elapsedMs += duration
                }
                phases.add(TimelinePhase(work, part.phase, phaseStart, elapsedMs))
            }
        }
        return PremiereTimeline(phases, segments)
    }
}

package voice.contests.service

import org.springframework.stereotype.Service
import voice.contests.entity.ContestEntity
import voice.contests.entity.PremiereEntity
import voice.contests.premiere.LivePlaylist
import voice.contests.premiere.PremiereTimeline
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.PremiereWindowRepository
import voice.contracts.contests.PremierePhase.RATING
import voice.contracts.contests.PremiereStatus
import voice.notifications.api.NotificationSender
import voice.studio.api.StudioProjects
import java.time.Instant

@Service
internal class PremiereProgress(
    private val windows: PremiereWindowRepository,
    private val programs: ContestProgramRepository,
    private val playlist: LivePlaylist,
    private val projects: StudioProjects,
    private val notices: NotificationSender,
) {
    fun advance(contest: ContestEntity, premiere: PremiereEntity, timeline: PremiereTimeline, now: Instant) {
        val position = premiere.position(now).coerceAtMost(timeline.durationMs)
        val finished = position == timeline.durationMs
        val phase = if (finished) -1 else timeline.phaseAt(position)
        if (premiere.currentPhase != phase) {
            premiere.currentPhase = phase
            premiere.revision += 1
        }

        val started = checkNotNull(premiere.runningSince)
        val ratingPhases = timeline.phases.filter { it.phase == RATING }.associateBy { it.work.versionId }
        for (window in windows.findAllByPremiereId(premiere.id)) {
            val slot = ratingPhases.getValue(window.id)
            if (position >= slot.endMs) {
                window.status = "CLOSED"
            } else if (position >= slot.startMs) {
                window.status = "OPEN"
                window.opensAt = window.opensAt ?: started.plusMillis(slot.startMs - premiere.elapsedMs)
                window.closesAt = started.plusMillis(slot.endMs - premiere.elapsedMs)
            }
        }

        playlist.publish(premiere, timeline, position, finished)
        if (finished) {
            premiere.status = PremiereStatus.FINISHED
            premiere.elapsedMs = position
            premiere.runningSince = null
            contest.status = "FINISHED"
            premiere.revision += 1
            notifyParticipants(premiere, "Опубликованы результаты конкурса")
        }
    }

    fun pause(premiere: PremiereEntity, now: Instant) {
        premiere.elapsedMs = premiere.position(now)
        premiere.runningSince = null
        premiere.status = PremiereStatus.PAUSED

        windows.findAllByPremiereId(premiere.id).filter { it.status == "OPEN" }.forEach {
            it.status = "PAUSED"
            it.closesAt = null
        }
    }

    fun cancel(contest: ContestEntity, premiere: PremiereEntity, timeline: PremiereTimeline?, now: Instant) {
        if (premiere.publishedSegment >= 0 && timeline != null) {
            playlist.publish(premiere, timeline, premiere.position(now), ended = true)
        }
        premiere.status = PremiereStatus.CANCELLED
        premiere.elapsedMs = premiere.position(now)
        premiere.runningSince = null
        premiere.currentPhase = -1
        contest.status = "CANCELLED"

        windows.findAllByPremiereId(premiere.id).filter { it.status != "CLOSED" }.forEach {
            it.status = "CANCELLED"
            it.closesAt = now
        }
        notifyParticipants(premiere, "Премьера конкурса отменена")
    }

    private fun notifyParticipants(premiere: PremiereEntity, message: String) {
        val recipients = (projects.contestParticipants(premiere.id) + programs.submittedMembers(premiere.id)).toSet()
        recipients.forEach { notices.send(it, message, "?contest=${premiere.id}") }
    }
}

package voice.contests.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import voice.contests.premiere.LivePlaylist
import voice.contests.repository.PremierePreparationRepository
import voice.contests.repository.PremiereRepository
import voice.contests.repository.PremiereWindowRepository
import voice.contracts.contests.PremierePhase
import voice.contracts.contests.PremiereState
import voice.contracts.contests.PremiereStatus
import voice.contracts.contests.RatingWindow
import voice.contracts.web.missing
import java.util.UUID

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
internal class PremiereQueries(
    private val contests: ContestService,
    private val premieres: PremiereRepository,
    private val preparations: PremierePreparationRepository,
    private val planning: PremierePlanning,
    private val windows: PremiereWindowRepository,
    private val playlist: LivePlaylist,
) {
    fun visible(id: UUID) {
        if (contests.get(id).status == "DRAFT") missing("Премьера ещё не опубликована")
    }

    fun state(id: UUID): PremiereState {
        val contest = contests.get(id)
        if (contest.status == "DRAFT") missing("Премьера ещё не опубликована")
        val premiere = premieres.findByIdOrNull(id)
        val status = premiere?.status ?: PremiereStatus.WAITING
        val now = premieres.serverTime()
        val position = premiere?.position(now) ?: 0
        val elapsed = if (premiere != null && status == PremiereStatus.RUNNING) premiere.elapsedMs else position
        val jobs = preparations.findAllByPremiereId(id)

        val active = premiere?.currentPhase?.takeIf { it >= 0 }
        val phase = active?.let { planning.timeline(id)?.phases?.getOrNull(it) }
        val remaining = phase?.let { (it.endMs - position).coerceAtLeast(0) }
        val phaseEndsAt = phase?.let { premiere?.runningSince?.plusMillis(it.endMs - elapsed) }
        val window = phase?.takeIf { it.phase == PremierePhase.RATING }?.let {
            windows.findByIdOrNull(it.work.versionId)?.let { record ->
                record.opensAt?.let { opensAt -> RatingWindow(record.id, opensAt, record.closesAt) }
            }
        }

        return PremiereState(
            id,
            status,
            premiere?.revision ?: -1,
            contest.premiereAt.toInstant(),
            now,
            jobs.count { it.status == "READY" },
            jobs.size,
            jobs.count { it.status == "FAILED" },
            phase?.phase,
            phase?.work,
            position,
            phaseEndsAt,
            remaining,
            window,
            if ((premiere?.publishedSegment ?: -1) >= 0 && active != null) playlist.url(id) else null,
        )
    }
}

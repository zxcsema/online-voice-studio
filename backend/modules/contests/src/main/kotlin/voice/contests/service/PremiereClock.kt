package voice.contests.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.entity.ContestEntity
import voice.contests.entity.PremiereCommandEntity
import voice.contests.entity.PremiereEntity
import voice.contests.premiere.PremiereTimeline
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.ContestRepository
import voice.contests.repository.PremiereCommandRepository
import voice.contests.repository.PremierePreparationRepository
import voice.contests.repository.PremiereRepository
import voice.contracts.contests.PremiereAction
import voice.contracts.contests.PremiereCommandStatus
import voice.contracts.contests.PremiereStatus
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Service
internal class PremiereClock(
    private val contests: ContestRepository,
    private val premieres: PremiereRepository,
    private val commands: PremiereCommandRepository,
    private val preparations: PremierePreparationRepository,
    private val programs: ContestProgramRepository,
    private val planning: PremierePlanning,
    private val progress: PremiereProgress,
) {
    @Transactional
    fun tick(id: UUID) {
        val contest = contests.findForUpdate(id) ?: return
        val premiere = premieres.findByIdOrNull(id) ?: return
        val now = premieres.serverTime()
        if (contest.status == "PROGRAM" && premiere.status == PremiereStatus.WAITING) {
            planning.initialize(id, now)
        }

        val timeline = planning.timeline(id)
        if (premiere.status == PremiereStatus.RUNNING) {
            progress.advance(contest, premiere, checkNotNull(timeline), now)
        }
        val pending = commands.findAllByPremiereIdAndStatusOrderByCreatedAtAscIdAsc(id, PremiereCommandStatus.PENDING)
        for (command in pending) {
            apply(command, contest, premiere, timeline, now)
        }
        if (premiere.status == PremiereStatus.WAITING && timeline != null && now >= contest.premiereAt.toInstant()) {
            start(contest, premiere, timeline, now)
        }
    }

    private fun apply(
        command: PremiereCommandEntity,
        contest: ContestEntity,
        premiere: PremiereEntity,
        timeline: PremiereTimeline?,
        now: Instant,
    ) {
        val message = when (command.action) {
            PremiereAction.START -> startNow(contest, premiere, timeline, now)
            PremiereAction.PAUSE -> {
                if (premiere.status != PremiereStatus.RUNNING) {
                    "Пауза доступна во время эфира"
                } else {
                    progress.pause(premiere, now)
                    null
                }
            }
            PremiereAction.RESUME -> {
                if (premiere.status != PremiereStatus.PAUSED) {
                    "Премьера не на паузе"
                } else {
                    start(contest, premiere, checkNotNull(timeline), now)
                    null
                }
            }
            PremiereAction.CANCEL -> cancel(contest, premiere, timeline, now)
            PremiereAction.RETRY_PREPARATION -> retry(premiere, now)
        }
        command.message = message
        command.status = if (message == null) PremiereCommandStatus.APPLIED else PremiereCommandStatus.REJECTED
        if (message == null) premiere.revision += 1
    }

    private fun startNow(
        contest: ContestEntity,
        premiere: PremiereEntity,
        timeline: PremiereTimeline?,
        now: Instant,
    ): String? {
        if (premiere.status != PremiereStatus.WAITING) return "Премьера уже началась или отменена"
        if (timeline == null) return "Дождитесь подготовки всех работ"
        if (now <= contest.deadline.toInstant()) return "Дождитесь окончания приёма заявок"

        if (now < contest.premiereAt.toInstant()) contest.premiereAt = now.atOffset(ZoneOffset.UTC)
        start(contest, premiere, timeline, now)
        return null
    }

    private fun start(contest: ContestEntity, premiere: PremiereEntity, timeline: PremiereTimeline, now: Instant) {
        premiere.status = PremiereStatus.RUNNING
        premiere.runningSince = now
        premiere.revision += 1
        progress.advance(contest, premiere, timeline, now)
    }

    private fun cancel(
        contest: ContestEntity,
        premiere: PremiereEntity,
        timeline: PremiereTimeline?,
        now: Instant,
    ): String? {
        if (premiere.status in setOf(PremiereStatus.FINISHED, PremiereStatus.CANCELLED)) {
            return "Премьера уже завершена или отменена"
        }
        if (contest.status == "OPEN") programs.clear(premiere.id)
        progress.cancel(contest, premiere, timeline, now)
        return null
    }

    private fun retry(premiere: PremiereEntity, now: Instant): String? {
        if (premiere.status != PremiereStatus.WAITING) return "Премьера уже началась или отменена"
        val failed = preparations.findAllByPremiereId(premiere.id).filter { it.status == "FAILED" }
        if (failed.isEmpty()) return "Нет работ с ошибками подготовки"
        failed.forEach { it.retry(now) }
        return null
    }
}

package voice.contests.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import voice.contests.entity.ContestEntity
import voice.contests.repository.ContestRepository
import voice.contests.repository.PremiereRepository
import voice.contracts.contests.ContestDetails
import voice.contracts.contests.ContestInput
import voice.contracts.contests.ContestSummary
import voice.contracts.contests.PremiereStatus
import voice.contracts.studio.ProjectRequest
import voice.contracts.web.conflict
import voice.contracts.web.forbidden
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.studio.api.StudioProjects
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ContestService(
    private val contests: ContestRepository,
    private val programs: ContestProgramService,
    private val premieres: PremiereRepository,
    private val assets: MediaAssets,
    private val projects: StudioProjects,
    private val notices: NotificationSender,
) {
    fun get(id: UUID, lock: Boolean = false): ContestEntity =
        (if (lock) contests.findForUpdate(id) else contests.findByIdOrNull(id)) ?: missing("Конкурс не найден")

    fun own(id: UUID, subject: String, lock: Boolean = false): ContestEntity =
        get(id, lock).also { if (it.organizer != subject) missing("Конкурс не найден") }

    fun list(subject: String? = null): List<ContestSummary> {
        val list = if (subject == null) {
            contests.findAllByStatusNotOrderByDeadlineDesc("DRAFT")
        } else {
            contests.findAllByOrganizerOrderByDeadlineDesc(subject)
        }
        return list.map(ContestEntity::summary)
    }

    fun detail(id: UUID, subject: String?): ContestDetails {
        val contest = get(id)
        if (contest.status == "DRAFT" && contest.organizer != subject) missing("Конкурс не найден")

        val program = if (contest.status in setOf("PROGRAM", "FINISHED", "CANCELLED") ||
            contest.organizer == subject
        ) {
            programs.list(id)
        } else {
            emptyList()
        }

        return ContestDetails(contest.summary(), assets.link(contest.sourceId), program)
    }

    @Transactional
    fun save(id: UUID?, subject: String, body: ContestInput, file: MultipartFile?): UUID {
        val existing = id?.let { own(it, subject, true) }
        if (existing != null &&
            existing.status != "DRAFT"
        ) {
            conflict("Правила и исходник зафиксированы при открытии приёма")
        }
        if (body.deadline.toInstant() <= Instant.now() || body.premiereAt <= body.deadline) {
            invalid("Дедлайн должен быть в будущем, а премьера — после дедлайна")
        }

        val source = file?.takeUnless(MultipartFile::isEmpty)?.let { assets.upload(it, video = true).id }
            ?: existing?.sourceId ?: invalid("Загрузите общий исходник")
        if (existing == null) {
            val created = contests.save(
                ContestEntity(subject, body.title.trim(), body.rules.trim(), source, body.deadline, body.premiereAt),
            )
            return checkNotNull(created.id)
        }

        existing.title = body.title.trim()
        existing.rules = body.rules.trim()
        existing.sourceId = source
        existing.deadline = body.deadline
        existing.premiereAt = body.premiereAt
        return checkNotNull(existing.id)
    }

    @Transactional
    fun open(id: UUID, subject: String) {
        val contest = own(id, subject, true)
        if (contest.status != "DRAFT" ||
            contest.deadline.toInstant() <= Instant.now()
        ) {
            conflict("Приём заявок нельзя открыть")
        }
        contest.status = "OPEN"
    }

    @Transactional
    fun close(id: UUID, subject: String) {
        val contest = own(id, subject, true)
        if (contest.status != "OPEN") conflict("Конкурс недоступен для завершения приёма")

        val now = premieres.serverTime()
        if (now < contest.deadline.toInstant()) contest.deadline = now.atOffset(ZoneOffset.UTC)
    }

    @Transactional
    fun reschedule(id: UUID, subject: String, premiereAt: OffsetDateTime) {
        val contest = own(id, subject, true)
        if (contest.status == "DRAFT") conflict("Измените дату в черновике конкурса")
        val premiere = premieres.findByIdOrNull(id)
        if (premiere != null && premiere.status != PremiereStatus.WAITING) {
            conflict("Перенос доступен только до начала премьеры")
        }
        if (premiereAt.toInstant() <= Instant.now() || premiereAt <= contest.deadline) {
            invalid("Новая дата должна быть в будущем и после дедлайна")
        }
        if (premiereAt.toInstant() == contest.premiereAt.toInstant()) return
        contest.premiereAt = premiereAt
        if (premiere != null) premiere.revision += 1

        projects.contestParticipants(id).forEach {
            notices.send(it, "Изменилась дата премьеры конкурса", "?contest=$id")
        }
    }

    @Transactional
    fun createProject(id: UUID, subject: String, body: ProjectRequest): UUID {
        val contest = get(id, true)
        if (subject == contest.organizer) forbidden("Организатор не участвует в своём конкурсе")
        if (!contest.accepting()) conflict("Конкурс сейчас не принимает заявки")
        projects.ownedContestProjects(id, subject).firstOrNull()?.let { return it }
        return projects.createContestProject(subject, body, id, contest.sourceId, contest.organizer)
    }
}

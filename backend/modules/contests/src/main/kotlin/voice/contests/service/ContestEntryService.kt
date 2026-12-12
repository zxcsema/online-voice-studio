package voice.contests.service

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.entity.ContestEntryEntity
import voice.contests.entity.ContestEntryVersionEntity
import voice.contests.repository.ContestEntryRepository
import voice.contests.repository.ContestEntryVersionRepository
import voice.contracts.contests.EntryDecision
import voice.contracts.contests.EntryInput
import voice.contracts.contests.EntryVersion
import voice.contracts.studio.Credit
import voice.contracts.web.conflict
import voice.contracts.web.forbidden
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.production.api.ApprovedBuilds
import voice.studio.api.StudioProjects
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ContestEntryService(
    private val repository: ContestEntryRepository,
    private val versionRepository: ContestEntryVersionRepository,
    private val contests: ContestService,
    private val projects: StudioProjects,
    private val builds: ApprovedBuilds,
    private val mapper: ObjectMapper,
    private val assets: MediaAssets,
    private val notices: NotificationSender,
) {
    fun list(id: UUID, subject: String): List<EntryVersion> {
        val contest = contests.get(id)
        if (contest.status == "DRAFT" && contest.organizer != subject) missing("Конкурс не найден")

        val versions = if (contest.organizer == subject) {
            versionRepository.versions(id)
        } else {
            val owned = projects.ownedContestProjects(id, subject)
            if (owned.isEmpty()) return emptyList()
            versionRepository.versionsForProjects(id, owned)
        }

        return versions.filter { projects.isActive(it.projectId) }.map {
            EntryVersion(
                it.id, it.entryId, it.projectId, it.buildId, it.version, it.current, it.withdrawn,
                it.title, it.status, it.note, it.decidedBy, it.decidedAt, it.submittedAt,
                mapper.readValue(it.credits, object : TypeReference<List<Credit>>() {}),
                assets.link(it.assetId, it.projectId),
            )
        }
    }

    @Transactional
    fun submit(id: UUID, subject: String, body: EntryInput): UUID {
        val contest = contests.get(id, true)
        if (contest.organizer == subject) forbidden("Организатор не участвует в своём конкурсе")
        val project = projects.owner(body.projectId, subject, true)
        if (!contest.accepting()) conflict("Срок подачи заявки завершён")
        if (project.contestId != id) conflict("Нужен проект на общем исходнике конкурса")

        val existing = repository.findByContestIdAndProjectId(id, project.id)
        val otherProjects = projects.ownedContestProjects(id, subject).filter { it != project.id }
        if (otherProjects.isNotEmpty() && repository.existsByContestIdAndProjectIdInAndWithdrawnFalse(id, otherProjects)) {
            conflict("У режиссёра уже есть заявка. Обновите её в исходном проекте")
        }
        val title = body.title.trim()
        if (existing != null && !existing.withdrawn) {
            val current = versionRepository.findByEntryIdAndVersion(checkNotNull(existing.id), existing.currentVersion)
            if (current?.buildId == body.buildId && current.title == title) return checkNotNull(current.id)
        }

        val build = builds.approved(project.id, project.revision, body.buildId)
        if (build.sourceId != contest.sourceId) conflict("Нужен проект на общем исходнике конкурса")

        val entry = if (existing == null) {
            repository.save(ContestEntryEntity(id, project.id))
        } else {
            existing.currentVersion += 1
            existing.withdrawn = false
            existing
        }

        val credits = mapper.writeValueAsString(build.credits)
        val version = versionRepository.saveAndFlush(
            ContestEntryVersionEntity(
                checkNotNull(entry.id),
                entry.currentVersion,
                build.id,
                build.resultId,
                title,
                credits,
            ),
        )

        val versionId = checkNotNull(version.id)
        versionRepository.snapshotMembers(versionId)

        notices.send(contest.organizer, "На конкурс подана заявка", "?contest=$id")
        return versionId
    }

    @Transactional
    fun decide(id: UUID, version: UUID, subject: String, body: EntryDecision) {
        val contest = contests.own(id, subject, true)
        if (contest.status != "OPEN") conflict("Решения по заявкам закрыты")
        if (!body.admit && body.note.isBlank()) invalid("Укажите причину отклонения")

        val status = if (body.admit) "ADMITTED" else "REJECTED"
        val projectId = versionRepository.decide(id, version, subject, status, body.note.trim())
            ?: conflict("Можно проверить только действующую версию на рассмотрении")

        val owner = projects.project(projectId).ownerSubject

        notices.send(owner, if (body.admit) "Заявка допущена" else "Заявка отклонена", "?contest=$id")
    }

    @Transactional
    fun withdraw(id: UUID, entry: UUID, subject: String) {
        if (contests.get(id, true).status != "OPEN") conflict("Программа утверждена")
        val owned = projects.ownedContestProjects(id, subject)
        if (owned.isEmpty() || repository.withdraw(id, entry, owned) == 0) missing("Заявка не найдена")
    }
}

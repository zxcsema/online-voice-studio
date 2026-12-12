package voice.studio.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.studio.Credit
import voice.contracts.studio.ProjectRequest
import voice.contracts.studio.WorkspaceProject
import voice.contracts.web.forbidden
import voice.contracts.web.conflict
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.media.api.ProjectMediaAccess
import voice.studio.api.ProjectContext
import voice.studio.api.StudioProjects
import voice.studio.entity.Project
import voice.studio.entity.ProjectSourceEntity
import voice.studio.entity.ProjectSourceId
import voice.studio.repository.ProjectMembershipRepository
import voice.studio.repository.ProjectRepository
import voice.studio.repository.ProjectSourceRepository
import java.util.UUID

@Service
internal class ProjectAccess(
    private val repository: ProjectRepository,
    private val sources: ProjectSourceRepository,
    private val membership: ProjectMembershipRepository,
    private val profiles: ProfileDirectory,
) : StudioProjects, ProjectMediaAccess {
    override fun project(id: UUID, lock: Boolean): ProjectContext {
        if (lock && repository.findForUpdate(id) == null) missing("Проект не найден")
        return repository.context(id) ?: missing("Проект не найден")
    }

    override fun owner(id: UUID, subject: String, lock: Boolean): ProjectContext =
        project(id, lock).also { if (it.ownerSubject != subject) missing("Проект не найден") }

    override fun editor(id: UUID, subject: String): ProjectContext =
        owner(id, subject, true).also(::requireEditable)

    fun requireEditable(project: ProjectContext) {
        if (project.publishedAt != null) conflict("Опубликованный проект доступен только для просмотра")
    }

    fun engineer(project: ProjectContext, subject: String): Boolean =
        project.ownerSubject != subject && membership.active(project.id, subject, engineersOnly = true)

    override fun mixer(id: UUID, subject: String, lock: Boolean): ProjectContext {
        val project = view(id, subject, lock)
        if (!engineer(project, subject)) forbidden("Сведение и запуск сборки доступны звукорежиссёру проекта")
        if (lock) requireEditable(project)
        return project
    }

    override fun production(id: UUID, subject: String): ProjectContext = view(id, subject).also {
        if (it.ownerSubject != subject && !engineer(it, subject)) forbidden("Сборки доступны производственной команде")
    }

    override fun view(id: UUID, subject: String, lock: Boolean): ProjectContext {
        val project = project(id, lock)
        if (project.ownerSubject != subject && !membership.active(id, subject, engineersOnly = false)) {
            missing("Проект не найден")
        }
        return project
    }

    fun actor(projectId: UUID, characterId: UUID, subject: String): Boolean =
        membership.actor(projectId, characterId, subject)

    fun list(subject: String): List<WorkspaceProject> = membership.list(subject)

    override fun change(id: UUID) {
        repository.advanceRevision(id)
    }

    override fun publish(id: UUID) {
        repository.markPublished(id)
    }

    override fun isActive(id: UUID): Boolean = repository.existsByIdAndArchivedAtIsNull(id)

    override fun recipients(project: ProjectContext): List<String> =
        (membership.members(project.id) + project.ownerSubject).distinct()

    override fun productionRecipients(id: UUID): List<String> = membership.productionRecipients(id)

    override fun contestParticipants(contest: UUID): List<String> = membership.contestParticipants(contest)

    override fun ownedContestProjects(contest: UUID, subject: String): List<UUID> =
        repository.ownedContestProjects(contest, subject)

    override fun credits(id: UUID, engineerSubject: String?): List<Credit> {
        val roles = membership.roles(id).toMutableList()
        if (engineerSubject != null && roles.none { it.subject == engineerSubject && it.kind == "ENGINEER" }) {
            roles.add(ProjectMembershipRepository.Role(engineerSubject, "Звукорежиссёр", "ENGINEER"))
        }
        val names = profiles.bySubjects(roles.map { it.subject })
        return roles.map { role ->
            val profile = names[role.subject]
            Credit(role.subject, profile?.username, profile?.name ?: "Участник", role.role, role.kind)
        }.sortedWith(compareBy(Credit::role, Credit::name))
    }

    @Transactional
    override fun createContestProject(
        subject: String,
        input: ProjectRequest,
        contestId: UUID,
        sourceId: UUID,
        organizer: String,
    ): UUID {
        if (subject == organizer) forbidden("Организатор не может участвовать в командах своего конкурса")
        val project = repository.saveAndFlush(
            Project(
                input.title.trim(),
                input.description,
                subject,
                organizer,
                sourceId,
                contestId,
            ),
        )
        val id = project.toResponse().id
        sources.save(ProjectSourceEntity(ProjectSourceId(id, 1), sourceId))
        return id
    }
}

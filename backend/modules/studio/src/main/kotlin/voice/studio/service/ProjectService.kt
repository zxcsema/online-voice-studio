package voice.studio.service

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import voice.contracts.studio.ProjectRequest
import voice.contracts.studio.ProjectResponse
import voice.contracts.web.conflict
import voice.contracts.web.missing
import voice.studio.entity.Project
import voice.studio.repository.ProjectRepository
import java.time.OffsetDateTime
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ProjectService(private val repository: ProjectRepository, private val access: ProjectAccess) {
    @Transactional
    fun create(ownerSubject: String, request: ProjectRequest): ProjectResponse {
        val project = Project(
            title = request.title,
            description = request.description,
            ownerSubject = ownerSubject,
        )

        return repository.save(project).toResponse()
    }

    fun list(ownerSubject: String): List<ProjectResponse> =
        repository.findAllByOwnerSubjectAndArchivedAtIsNull(ownerSubject).map(Project::toResponse)

    fun get(id: UUID, ownerSubject: String): ProjectResponse = findProject(id, ownerSubject).toResponse()

    @Transactional
    fun update(id: UUID, ownerSubject: String, request: ProjectRequest): ProjectResponse {
        access.editor(id, ownerSubject)
        val project = findProject(id, ownerSubject)
        project.title = request.title
        project.description = request.description

        return project.toResponse()
    }

    @Transactional
    fun archive(id: UUID, ownerSubject: String) {
        val project = lockOwnedProject(id, ownerSubject)
        if (project.archivedAt != null) return
        if (repository.hasContestPublication(id)) {
            conflict("Проект связан с действующей заявкой или утверждённой программой конкурса")
        }
        project.archivedAt = OffsetDateTime.now()
    }

    @Transactional
    fun restore(id: UUID, ownerSubject: String) {
        lockOwnedProject(id, ownerSubject).archivedAt = null
    }

    private fun lockOwnedProject(id: UUID, ownerSubject: String): Project =
        repository.findForUpdate(id)?.takeIf { it.ownerSubject == ownerSubject } ?: missing("Проект не найден")

    private fun findProject(id: UUID, ownerSubject: String): Project =
        repository.findByIdAndOwnerSubjectAndArchivedAtIsNull(id, ownerSubject)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Проект не найден")
}

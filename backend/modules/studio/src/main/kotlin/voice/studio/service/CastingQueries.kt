package voice.studio.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import voice.contracts.studio.CastingResponse
import voice.contracts.studio.MyApplicationResponse
import voice.studio.entity.CastingApplication
import voice.studio.repository.CastingApplicationRepository
import voice.studio.repository.CastingRepository
import voice.studio.repository.ProjectRepository
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CastingQueries(
    private val projects: ProjectRepository,
    private val castings: CastingRepository,
    private val applications: CastingApplicationRepository,
) {
    fun listMine(subject: String): List<MyApplicationResponse> = applications.findMyApplications(subject)

    fun getForOwner(projectId: UUID, owner: String): CastingResponse {
        if (projects.findByIdAndOwnerSubjectAndArchivedAtIsNull(projectId, owner) == null) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Проект не найден")
        }
        val casting = castings.findByIdOrNull(projectId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Пробы не найдены")
        val candidates = applications.findAllByProjectIdOrderByCandidateNameAsc(projectId)
        return casting.toResponse(candidates.map(CastingApplication::toResponse))
    }
}

package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import voice.contracts.studio.MyApplicationResponse
import voice.studio.entity.CastingApplication
import java.util.UUID

interface CastingApplicationRepository : JpaRepository<CastingApplication, UUID> {
    fun findAllByProjectIdOrderByCandidateNameAsc(projectId: UUID): List<CastingApplication>

    @Query(
        """
        select new voice.contracts.studio.MyApplicationResponse(p.id, p.title, c.role, a.message, a.status)
        from CastingApplication a
        join Casting c on c.projectId = a.projectId
        join Project p on p.id = a.projectId
        where a.candidateSubject = :subject and p.archivedAt is null
        order by p.title, p.id
        """,
    )
    fun findMyApplications(subject: String): List<MyApplicationResponse>
}

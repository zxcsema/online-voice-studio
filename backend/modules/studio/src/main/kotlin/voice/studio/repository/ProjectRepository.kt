package voice.studio.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.studio.api.ProjectContext
import voice.studio.entity.Project
import java.util.UUID

interface ProjectRepository : JpaRepository<Project, UUID> {
    fun findAllByOwnerSubjectAndArchivedAtIsNull(ownerSubject: String): List<Project>

    fun findByIdAndOwnerSubjectAndArchivedAtIsNull(id: UUID, ownerSubject: String): Project?

    fun existsByIdAndArchivedAtIsNull(id: UUID): Boolean

    @Query(
        """
        select new voice.studio.api.ProjectContext(
          p.id, p.title, p.description, p.ownerSubject, p.sourceId, p.contestId, p.excludedSubject, p.revision,
          p.publishedAt)
        from Project p where p.id = :id and p.archivedAt is null
        """,
    )
    fun context(id: UUID): ProjectContext?

    @Query(
        """
        select p.id from Project p where p.contestId = :contest and p.ownerSubject = :subject
        and p.archivedAt is null order by p.id
        """,
    )
    fun ownedContestProjects(contest: UUID, subject: String): List<UUID>

    @Modifying
    @Query(value = "UPDATE projects SET published_at = now() WHERE id = :id AND published_at IS NULL", nativeQuery = true)
    fun markPublished(id: UUID): Int

    @Query(
        value = """
        SELECT EXISTS (
            SELECT 1
            FROM contest_entries e
            JOIN contests c ON c.id = e.contest_id
            LEFT JOIN entry_versions v ON v.entry_id = e.id
            LEFT JOIN contest_program slot ON slot.contest_id = c.id AND slot.entry_version_id = v.id
            WHERE e.project_id = :id AND (
                (NOT e.withdrawn AND c.status IN ('OPEN', 'PROGRAM'))
                OR (slot.entry_version_id IS NOT NULL AND c.status IN ('PROGRAM', 'FINISHED', 'CANCELLED'))
            )
        )
        """,
        nativeQuery = true,
    )
    fun hasContestPublication(id: UUID): Boolean

    @Modifying
    @Query(value = "UPDATE projects SET revision=revision+1 WHERE id=:id", nativeQuery = true)
    fun advanceRevision(id: UUID): Int

    @Modifying
    @Query(value = "UPDATE projects SET source_id=:asset WHERE id=:id", nativeQuery = true)
    fun setSource(id: UUID, asset: UUID): Int

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    fun findForUpdate(id: UUID): Project?
}

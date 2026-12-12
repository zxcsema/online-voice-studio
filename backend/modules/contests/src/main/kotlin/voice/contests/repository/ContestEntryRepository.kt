package voice.contests.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.ContestEntryEntity
import java.util.UUID

internal interface ContestEntryRepository : JpaRepository<ContestEntryEntity, UUID> {
    fun findByContestIdAndProjectId(contestId: UUID, projectId: UUID): ContestEntryEntity?

    fun existsByContestIdAndProjectIdInAndWithdrawnFalse(contestId: UUID, projectIds: List<UUID>): Boolean

    @Modifying
    @Query(
        """
        update ContestEntryEntity e set e.withdrawn = true
        where e.id = :entry and e.contestId = :contest and e.projectId in :projects
        """,
    )
    fun withdraw(contest: UUID, entry: UUID, projects: List<UUID>): Int
}

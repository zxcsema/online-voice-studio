package voice.contests.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.ContestEntity
import java.util.UUID

internal interface ContestRepository : JpaRepository<ContestEntity, UUID> {
    fun findAllByStatusNotOrderByDeadlineDesc(status: String): List<ContestEntity>

    fun findAllByOrganizerOrderByDeadlineDesc(organizer: String): List<ContestEntity>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ContestEntity c where c.id = :id")
    fun findForUpdate(id: UUID): ContestEntity?
}

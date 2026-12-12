package voice.contests.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.PremiereWindow
import java.util.UUID

internal interface PremiereWindowRepository : JpaRepository<PremiereWindow, UUID> {
    @Query("SELECT w.premiereId FROM PremiereWindow w WHERE w.id=:id")
    fun premiereId(id: UUID): UUID?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM PremiereWindow w WHERE w.id=:id")
    fun findLocked(id: UUID): PremiereWindow?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findAllByPremiereId(premiereId: UUID): List<PremiereWindow>
}

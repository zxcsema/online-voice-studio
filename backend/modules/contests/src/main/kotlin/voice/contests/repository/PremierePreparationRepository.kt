package voice.contests.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.PremierePreparation
import java.util.UUID

internal interface PremierePreparationRepository : JpaRepository<PremierePreparation, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PremierePreparation p WHERE p.versionId=:id")
    fun findLocked(id: UUID): PremierePreparation?

    fun findAllByPremiereId(premiereId: UUID): List<PremierePreparation>

    @Query(
        value = """
        SELECT h.* FROM premiere_preparations h JOIN premieres p ON p.id=h.premiere_id
        WHERE h.status='QUEUED' AND p.status='WAITING'
        ORDER BY h.queued_at, h.version_id LIMIT 1 FOR UPDATE OF h SKIP LOCKED
        """,
        nativeQuery = true,
    )
    fun nextForDispatch(): PremierePreparation?
}

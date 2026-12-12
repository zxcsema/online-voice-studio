package voice.contests.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.PremiereEntity
import java.time.Instant
import java.util.UUID

internal interface PremiereRepository : JpaRepository<PremiereEntity, UUID> {
    @Query(
        value = """
        SELECT p.id FROM premieres p
        WHERE p.status = 'RUNNING'
           OR (p.status = 'WAITING' AND (
               EXISTS (SELECT 1 FROM contests c WHERE c.id=p.id AND c.premiere_at <= clock_timestamp())
               OR NOT EXISTS (SELECT 1 FROM premiere_preparations h WHERE h.premiere_id=p.id)
           ))
           OR EXISTS (SELECT 1 FROM premiere_commands q WHERE q.premiere_id=p.id AND q.status='PENDING')
        ORDER BY p.id
        """,
        nativeQuery = true,
    )
    fun due(): List<UUID>

    @Query(value = "SELECT clock_timestamp()", nativeQuery = true)
    fun serverTime(): Instant
}

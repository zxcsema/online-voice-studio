package voice.production.repository

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import voice.production.entity.MediaOutboxEntity
import java.util.UUID

internal interface MediaMessageRepository : Repository<MediaOutboxEntity, UUID> {
    @Modifying
    @Query(
        value = "INSERT INTO media_outbox(id,build_id,payload) VALUES (:id,:buildId,:payload)",
        nativeQuery = true,
    )
    fun enqueue(id: UUID, buildId: UUID, payload: String): Int

    @Query(
        value = "SELECT * FROM media_outbox ORDER BY created_at,id LIMIT 1 FOR UPDATE SKIP LOCKED",
        nativeQuery = true,
    )
    fun nextForDispatch(): MediaOutboxEntity?

    fun delete(record: MediaOutboxEntity)

    @Modifying
    @Query(value = "INSERT INTO media_inbox(id) VALUES (:id) ON CONFLICT DO NOTHING", nativeQuery = true)
    fun registerEvent(id: UUID): Int
}

package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.studio.entity.TakeReviewEntity
import java.util.UUID

internal interface TakeReviewRepository : JpaRepository<TakeReviewEntity, UUID> {
    fun findByTakeIdInOrderByCreatedAt(takes: List<UUID>): List<TakeReviewEntity>
}

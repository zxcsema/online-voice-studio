package voice.catalog.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.catalog.entity.ReleaseCommentEntity
import java.util.UUID

internal interface ReleaseCommentRepository : JpaRepository<ReleaseCommentEntity, UUID> {
    fun findAllByReleaseIdOrderByCreatedAtAscIdAsc(releaseId: UUID): List<ReleaseCommentEntity>
    fun existsByIdAndReleaseId(id: UUID, releaseId: UUID): Boolean
}

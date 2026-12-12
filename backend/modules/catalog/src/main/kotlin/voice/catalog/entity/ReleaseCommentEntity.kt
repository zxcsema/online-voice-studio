package voice.catalog.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.SourceType
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "release_comments")
internal class ReleaseCommentEntity(
    @Column(nullable = false, updatable = false) val releaseId: UUID,
    @Column(nullable = false, updatable = false) val subject: String,
    @Column(nullable = false, updatable = false, length = 2000) val body: String,
    @Column(updatable = false) val timeMs: Long?,
    @Column(updatable = false) val parentId: UUID?,
    @Column(nullable = false, updatable = false) val buildId: UUID,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null
}

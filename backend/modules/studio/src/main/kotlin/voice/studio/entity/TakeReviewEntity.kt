package voice.studio.entity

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
@Table(name = "take_reviews")
internal class TakeReviewEntity(
    @Column(nullable = false, updatable = false) val takeId: UUID,
    @Column(nullable = false, updatable = false) val reviewer: String,
    @Column(nullable = false, updatable = false, columnDefinition = "text") val status: String,
    @Column(nullable = false, updatable = false, length = 2000) val note: String,
    @Column(updatable = false) val timeMs: Long?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null
}

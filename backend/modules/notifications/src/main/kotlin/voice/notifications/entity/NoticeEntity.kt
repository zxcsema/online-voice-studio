package voice.notifications.entity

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
@Table(name = "notices")
internal class NoticeEntity(
    @Column(nullable = false) val subject: String,
    @Column(nullable = false, length = 500) val message: String,
    @Column(nullable = false, length = 500) val target: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null

    @Column
    var readAt: OffsetDateTime? = null
}

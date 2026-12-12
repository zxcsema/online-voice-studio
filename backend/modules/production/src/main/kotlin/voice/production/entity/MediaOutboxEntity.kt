package voice.production.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "media_outbox")
internal class MediaOutboxEntity(
    @Id val id: UUID,
    @Column(nullable = false, updatable = false) val buildId: UUID,
    @Column(nullable = false, updatable = false, columnDefinition = "text") val payload: String,
    @Column(nullable = false, insertable = false, updatable = false) val createdAt: OffsetDateTime,
)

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
@Table(name = "voice_takes")
internal class VoiceTakeEntity(
    @Column(nullable = false, updatable = false) val lineId: UUID,
    @Column(nullable = false, updatable = false) val version: Int,
    @Column(nullable = false, updatable = false) val assetId: UUID,
    @Column(nullable = false, updatable = false) val subject: String,
    @Column(updatable = false) val supersedes: UUID?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(nullable = false, columnDefinition = "text")
    var status: String = "DRAFT"

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null
}

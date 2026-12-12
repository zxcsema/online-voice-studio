package voice.catalog.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.SourceType
import org.hibernate.type.SqlTypes
import voice.contracts.catalog.ReleaseSummary
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "releases")
internal class ReleaseEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(nullable = false, updatable = false) val buildId: UUID,
    @Column(nullable = false, updatable = false) val sourceId: UUID,
    @Column(nullable = false, updatable = false) val assetId: UUID,
    @Column(nullable = false, updatable = false, length = 200) val title: String,
    @Column(nullable = false, updatable = false, columnDefinition = "text") val description: String,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false, columnDefinition = "jsonb") val credits: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null

    @Column(nullable = false, updatable = false)
    var visible: Boolean = true

    @Column(updatable = false)
    var canonicalReleaseId: UUID? = null

    @Column(updatable = false)
    var reissuedAt: OffsetDateTime? = null

    fun summary() = ReleaseSummary(
        checkNotNull(id), sourceId, title, description, visible, checkNotNull(createdAt), reissuedAt = reissuedAt,
    )
}

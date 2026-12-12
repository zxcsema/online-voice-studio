package voice.contests.entity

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
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "entry_versions")
internal class ContestEntryVersionEntity(
    @Column(nullable = false, updatable = false) val entryId: UUID,
    @Column(nullable = false, updatable = false) val version: Int,
    @Column(nullable = false, updatable = false) val buildId: UUID,
    @Column(nullable = false, updatable = false) val assetId: UUID,
    @Column(nullable = false, updatable = false, length = 200) val title: String,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false, columnDefinition = "jsonb") val credits: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @Column(nullable = false, columnDefinition = "text")
    var status: String = "SUBMITTED"

    @Column(length = 2000)
    var note: String? = null

    var decidedBy: String? = null
    var decidedAt: OffsetDateTime? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var submittedAt: OffsetDateTime? = null
}

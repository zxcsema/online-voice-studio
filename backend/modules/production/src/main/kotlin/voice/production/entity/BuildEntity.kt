package voice.production.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.CreationTimestamp
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.annotations.SourceType
import org.hibernate.type.SqlTypes
import voice.contracts.production.BuildReviewDecision
import voice.contracts.production.BuildStatus
import voice.contracts.production.MAX_BUILD_REVIEW_NOTE_LENGTH
import voice.production.MAX_BUILD_REQUEST_KEY_LENGTH
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "builds")
internal class BuildEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(nullable = false, updatable = false, length = MAX_BUILD_REQUEST_KEY_LENGTH) val requestKey: String,
    @Column(nullable = false, updatable = false, columnDefinition = "text") val requestBody: String,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false, columnDefinition = "jsonb") val snapshot: String,
    @Column(nullable = false, updatable = false) val revision: Long,
    @Column(updatable = false) val engineerSubject: String?,
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(updatable = false, columnDefinition = "jsonb") val credits: String?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    @CreationTimestamp(source = SourceType.DB)
    @Column(nullable = false, updatable = false)
    var createdAt: OffsetDateTime? = null

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, columnDefinition = "text")
    var status: BuildStatus = BuildStatus.ACCEPTED

    @Column(nullable = false)
    var progress: Int = 0

    var resultId: UUID? = null

    @Enumerated(EnumType.STRING)
    @Column(columnDefinition = "text")
    var decision: BuildReviewDecision? = null

    @Column(length = MAX_BUILD_REVIEW_NOTE_LENGTH)
    var note: String? = null

    var decidedAt: OffsetDateTime? = null

    var decidedBy: String? = null

    @Column(columnDefinition = "text")
    var error: String? = null
}

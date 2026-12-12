package voice.contests.entity

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "premiere_preparations")
internal class PremierePreparation(
    @Id val versionId: UUID,
    val premiereId: UUID,
    var queuedAt: Instant,
    var attempt: UUID = UUID.randomUUID(),
    var status: String = "QUEUED",
    @JdbcTypeCode(SqlTypes.JSON) var manifest: String? = null,
    var error: String? = null,
) {
    fun retry(now: Instant) {
        attempt = UUID.randomUUID()
        status = "QUEUED"
        queuedAt = now
        error = null
        manifest = null
    }
}

package voice.contests.entity

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.contests.PremiereStatus
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "premieres")
internal class PremiereEntity(
    @Id val id: UUID,
    @Enumerated(EnumType.STRING) var status: PremiereStatus = PremiereStatus.WAITING,
    var elapsedMs: Long = 0,
    var runningSince: Instant? = null,
    var currentPhase: Int = -1,
    var revision: Long = 0,
    var publishedSegment: Int = -1,
) {
    fun position(now: Instant): Long =
        elapsedMs + (runningSince?.let { (now.toEpochMilli() - it.toEpochMilli()).coerceAtLeast(0) } ?: 0)
}

package voice.contests.entity

import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "premiere_windows")
internal class PremiereWindow(
    @Id val id: UUID,
    val premiereId: UUID,
    var status: String = "WAITING",
    var opensAt: Instant? = null,
    var closesAt: Instant? = null,
)

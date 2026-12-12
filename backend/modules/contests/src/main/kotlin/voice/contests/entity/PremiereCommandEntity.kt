package voice.contests.entity

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.contests.PremiereAction
import voice.contracts.contests.PremiereCommandStatus
import voice.contracts.contests.PremiereCommandView
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "premiere_commands")
internal class PremiereCommandEntity(
    val premiereId: UUID,
    val subject: String,
    @Enumerated(EnumType.STRING) val action: PremiereAction,
    val createdAt: Instant,
    @Enumerated(EnumType.STRING) var status: PremiereCommandStatus = PremiereCommandStatus.PENDING,
    var message: String? = null,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    fun view() = PremiereCommandView(checkNotNull(id), status, message)
}

package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.studio.ApplicationResponse
import voice.contracts.studio.ApplicationStatus
import java.util.UUID

@Entity
@Table(name = "casting_applications")
class CastingApplication(
    @Column(nullable = false)
    val projectId: UUID,

    @Column(nullable = false)
    val candidateSubject: String,

    @Column(nullable = false)
    val candidateName: String,

    @Column(nullable = false, length = 1000)
    val message: String,

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: ApplicationStatus = ApplicationStatus.SUBMITTED,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null
        protected set

    fun toResponse() = ApplicationResponse(checkNotNull(id), candidateName, message, status)
}

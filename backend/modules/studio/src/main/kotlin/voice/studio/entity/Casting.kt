package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import voice.contracts.studio.ApplicationResponse
import voice.contracts.studio.CastingResponse
import java.util.UUID

@Entity
@Table(name = "castings")
class Casting(
    @Id
    val projectId: UUID,

    @Column(nullable = false, length = 100)
    val role: String,

    @Column(nullable = false, length = 1000)
    val brief: String,

    @Column(nullable = false)
    var open: Boolean = true,
) {
    fun toResponse(applications: List<ApplicationResponse>) = CastingResponse(role, brief, open, applications)
}

package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "assignments")
internal class AssignmentEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(updatable = false) val characterId: UUID?,
    @Column(nullable = false, updatable = false) val subject: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null

    var endedAt: OffsetDateTime? = null
}

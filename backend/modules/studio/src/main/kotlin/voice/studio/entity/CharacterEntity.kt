package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "characters")
internal class CharacterEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(nullable = false, length = 100) var name: String,
    @Column(nullable = false, length = 2000) var description: String,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null
}

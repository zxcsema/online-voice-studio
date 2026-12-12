package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "scenes")
internal class SceneEntity(
    @Column(nullable = false, updatable = false) val projectId: UUID,
    @Column(nullable = false, length = 160) var name: String,
    @Column(nullable = false) var startMs: Long,
    @Column(nullable = false) var endMs: Long,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    var id: UUID? = null
}

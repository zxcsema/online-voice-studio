package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.time.OffsetDateTime
import java.util.UUID

@Entity
@Table(name = "line_versions")
internal class LineRevisionEntity(
    @EmbeddedId val id: LineRevisionId,
    @Column(nullable = false, updatable = false) val sceneId: UUID,
    @Column(nullable = false, updatable = false) val characterId: UUID,
    @Column(nullable = false, updatable = false, length = 4000) val text: String,
    @Column(nullable = false, updatable = false) val startMs: Long,
    @Column(nullable = false, updatable = false) val endMs: Long,
    @Column(nullable = false, updatable = false) val required: Boolean,
    var dueAt: OffsetDateTime?,
) {
    var selectedTakeId: UUID? = null
}

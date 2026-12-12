package voice.studio.entity

import jakarta.persistence.Column
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "project_sources")
internal class ProjectSourceEntity(
    @EmbeddedId val id: ProjectSourceId,
    @Column(nullable = false, updatable = false) val assetId: UUID,
)

package voice.studio.entity

import jakarta.persistence.Embeddable
import java.io.Serializable
import java.util.UUID

@Embeddable
internal data class ProjectSourceId(val projectId: UUID, val version: Int) : Serializable

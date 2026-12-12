package voice.production.entity

import jakarta.persistence.Embeddable
import java.io.Serializable
import java.util.UUID

@Embeddable
internal data class MixVersionId(val projectId: UUID, val version: Int) : Serializable

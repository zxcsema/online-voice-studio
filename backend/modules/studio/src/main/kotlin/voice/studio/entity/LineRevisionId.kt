package voice.studio.entity

import jakarta.persistence.Embeddable
import java.io.Serializable
import java.util.UUID

@Embeddable
internal data class LineRevisionId(val lineId: UUID, val version: Int) : Serializable

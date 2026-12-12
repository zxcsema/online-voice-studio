package voice.studio.api

import java.util.UUID

data class CurrentLineMaterial(val lineId: UUID, val version: Int, val selectedTakeId: UUID?)

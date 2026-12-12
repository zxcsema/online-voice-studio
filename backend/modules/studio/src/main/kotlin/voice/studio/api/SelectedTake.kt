package voice.studio.api

import java.util.UUID

data class SelectedTake(val id: UUID, val assetId: UUID, val startMs: Long, val durationMs: Long)

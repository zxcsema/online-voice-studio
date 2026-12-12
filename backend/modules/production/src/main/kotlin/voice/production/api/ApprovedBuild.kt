package voice.production.api

import java.util.UUID
import voice.contracts.studio.Credit

data class ApprovedBuild(val id: UUID, val sourceId: UUID, val resultId: UUID, val credits: List<Credit>)

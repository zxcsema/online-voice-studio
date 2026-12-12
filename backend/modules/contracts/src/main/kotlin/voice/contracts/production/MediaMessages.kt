package voice.contracts.production

import java.time.Instant
import java.util.UUID

const val MEDIA_COMMANDS = "media.commands.v1"
const val MEDIA_EVENTS = "media.events.v1"
const val MEDIA_SCHEMA_VERSION = 1

const val BUILD_COMPLETED_PERCENT = 100
const val MAX_RUNNING_BUILD_PERCENT = BUILD_COMPLETED_PERCENT - 1

data class RenderTrack(
    val objectKey: String,
    val offsetMs: Long,
    val gain: Double,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val trackId: UUID? = null,
)
data class SnapshotLine(val lineId: UUID, val version: Int, val selectedTakeId: UUID?)
data class BuildSnapshot(
    val sourceId: UUID,
    val sourceKey: String,
    val revision: Long,
    val mixVersion: Int,
    val startMs: Long,
    val endMs: Long,
    val tracks: List<RenderTrack>,
    val preview: Boolean,
    val lines: List<SnapshotLine> = emptyList(),
)
data class MediaCommand(
    val messageId: UUID,
    val correlationId: UUID,
    val jobId: UUID,
    val type: MediaCommandType,
    val snapshot: BuildSnapshot? = null,
    val schemaVersion: Int = MEDIA_SCHEMA_VERSION,
    val occurredAt: Instant = Instant.now(),
)
data class MediaEvent(
    val messageId: UUID,
    val correlationId: UUID,
    val jobId: UUID,
    val type: MediaEventType,
    val progress: Int? = null,
    val result: RenderResult? = null,
    val reason: String? = null,
    val schemaVersion: Int = MEDIA_SCHEMA_VERSION,
    val occurredAt: Instant = Instant.now(),
)
data class RenderResult(val objectKey: String, val sizeBytes: Long, val durationMs: Long)

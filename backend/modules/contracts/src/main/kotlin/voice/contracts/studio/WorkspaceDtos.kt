package voice.contracts.studio

import jakarta.validation.constraints.*
import voice.contracts.media.MediaLink
import java.time.OffsetDateTime
import java.util.UUID

const val MAX_SCENE_NAME_LENGTH = 160
const val MAX_CHARACTER_NAME_LENGTH = 100
const val MAX_CHARACTER_DESCRIPTION_LENGTH = 2000
const val MAX_LINE_TEXT_LENGTH = 4000

data class WorkspaceProject(
    val id: UUID,
    val title: String,
    val description: String,
    val ownerSubject: String,
    val sourceId: UUID?,
    val contestId: UUID?,
    val revision: Long,
    val owner: Boolean,
    val engineer: Boolean,
    val published: Boolean,
    val archived: Boolean,
)

data class SourceVersion(val version: Int, val id: UUID, val durationMs: Long)

data class SceneInput(@field:NotBlank @field:Size(max = MAX_SCENE_NAME_LENGTH) val name: String, val startMs: Long, val endMs: Long)
data class Scene(val id: UUID, val name: String, val startMs: Long, val endMs: Long, val total: Int, val ready: Int)

data class CharacterInput(
    @field:NotBlank @field:Size(max = MAX_CHARACTER_NAME_LENGTH) val name: String,
    @field:Size(max = MAX_CHARACTER_DESCRIPTION_LENGTH) val description: String = "",
)

data class Character(val id: UUID, val name: String, val description: String, val actor: String?)
data class Member(val id: UUID, val subject: String, val name: String, val characterId: UUID?, val character: String?)
data class Credit(val subject: String, val username: String?, val name: String, val role: String, val kind: String)

data class LineInput(
    val sceneId: UUID,
    val characterId: UUID,
    @field:NotBlank @field:Size(max = MAX_LINE_TEXT_LENGTH) val text: String,
    val startMs: Long,
    val endMs: Long,
    val required: Boolean = true,
    val dueAt: OffsetDateTime? = null,
)

data class ScriptLine(
    val id: UUID,
    val version: Int,
    val sceneId: UUID,
    val characterId: UUID,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val required: Boolean,
    val dueAt: OffsetDateTime?,
    val selectedTakeId: UUID?,
    val assigned: Boolean,
    val recording: RecordingState,
)

enum class RecordingState { TO_RECORD, DRAFT, SUBMITTED, RETURNED, ACCEPTED, READY }

data class ActorTask(
    val projectId: UUID,
    val title: String,
    val lineId: UUID,
    val character: String,
    val text: String,
    val dueAt: OffsetDateTime?,
    val completed: Boolean,
    val recording: RecordingState,
)

data class ProjectPriority(
    val projectId: UUID,
    val title: String,
    val reviewLineId: UUID?,
    val reviewText: String?,
    val readyForMix: Boolean,
)

data class Workspace(
    val project: WorkspaceProject,
    val sources: List<SourceVersion>,
    val source: MediaLink?,
    val scenes: List<Scene>,
    val characters: List<Character>,
    val lines: List<ScriptLine>,
    val members: List<Member>,
    val progress: ProjectProgress,
)

data class ProjectProgress(val total: Int, val ready: Int)

data class AuditionInput(
    @field:NotBlank @field:Size(max = 2000) val brief: String,
    @field:NotBlank @field:Size(max = 2000) val sample: String,
)

data class Audition(
    val id: UUID,
    val characterId: UUID,
    val character: String,
    val projectId: UUID,
    val title: String,
    val brief: String,
    val sample: String,
    val open: Boolean,
    val own: Boolean,
    val canApply: Boolean,
)

data class AuditionTake(val id: UUID, val subject: String, val name: String, val message: String, val audio: MediaLink)
data class MyAudition(val id: UUID, val projectId: UUID, val title: String, val character: String, val status: String)
data class InvitationInput(
    val username: String? = null,
    val characterId: UUID? = null,
    val auditionTakeId: UUID? = null,
    val expiresAt: OffsetDateTime,
)

data class Invitation(
    val id: UUID,
    val projectId: UUID,
    val title: String,
    val character: String?,
    val name: String,
    val expiresAt: OffsetDateTime,
    val status: String,
)

data class InvitationAnswer(val accept: Boolean)

data class TakeReviewInput(val accept: Boolean, @field:Size(max = 2000) val note: String = "", val timeMs: Long? = null)
data class TakeReview(
    val status: String,
    val note: String,
    val timeMs: Long?,
    val reviewer: String,
    val createdAt: OffsetDateTime,
)

data class VoiceTake(
    val id: UUID,
    val version: Int,
    val subject: String,
    val name: String,
    val status: String,
    val supersedes: UUID?,
    val audio: MediaLink,
    val createdAt: OffsetDateTime,
    val reviews: List<TakeReview>,
)

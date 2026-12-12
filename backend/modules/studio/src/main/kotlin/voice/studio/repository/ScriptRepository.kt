package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import voice.contracts.studio.ActorTask
import voice.contracts.studio.ProjectPriority
import voice.contracts.studio.Scene
import voice.contracts.studio.ScriptLine
import voice.studio.entity.ScriptLineEntity
import java.util.UUID

internal interface ScriptRepository : JpaRepository<ScriptLineEntity, UUID> {
    data class CharacterRow(val id: UUID, val name: String, val description: String, val actorSubject: String?)
    data class MemberRow(val id: UUID, val subject: String, val characterId: UUID?, val character: String?)

    fun findByIdAndProjectId(id: UUID, projectId: UUID): ScriptLineEntity?

    @Query(
        value = """
        SELECT s.id,s.name,s.start_ms,s.end_ms,
          CAST(count(v.line_id) FILTER (WHERE v.required) AS integer) AS total,
          CAST(count(v.selected_take_id) FILTER (WHERE v.required) AS integer) AS ready
        FROM scenes s
        LEFT JOIN line_versions v ON v.scene_id=s.id AND EXISTS (
            SELECT 1 FROM script_lines l WHERE l.id=v.line_id AND l.current_version=v.version)
        WHERE s.project_id=:project GROUP BY s.id ORDER BY s.start_ms,s.id
        """,
        nativeQuery = true,
    )
    fun scenes(project: UUID): List<Scene>

    @Query(
        value = """
        SELECT c.id,c.name,c.description,a.subject AS actor_subject FROM characters c
        LEFT JOIN assignments a ON a.character_id=c.id AND a.ended_at IS NULL
        WHERE c.project_id=:project ORDER BY c.name
        """,
        nativeQuery = true,
    )
    fun characters(project: UUID): List<CharacterRow>

    @Query(
        value = """
        SELECT a.id,a.subject,a.character_id,c.name AS character FROM assignments a
        LEFT JOIN characters c ON c.id=a.character_id WHERE a.project_id=:project AND a.ended_at IS NULL
        """,
        nativeQuery = true,
    )
    fun members(project: UUID): List<MemberRow>

    @Query(SCRIPT_LINE_PROJECTION + " and l.currentVersion = v.id.version order by v.startMs, l.id")
    fun lines(project: UUID, subject: String): List<ScriptLine>

    @Query(SCRIPT_LINE_PROJECTION + " and l.id = :line order by v.id.version desc")
    fun history(project: UUID, subject: String, line: UUID): List<ScriptLine>

    @Query(
        """
        select new voice.contracts.studio.ActorTask(
            l.projectId, p.title, l.id, c.name, v.text, v.dueAt,
            case when v.selectedTakeId is null then false else true end, $RECORDING_STATE)
        from AssignmentEntity a join CharacterEntity c on c.id = a.characterId
        join Project p on p.id = a.projectId
        join LineRevisionEntity v on v.characterId = c.id
        join ScriptLineEntity l on l.id = v.id.lineId and l.currentVersion = v.id.version
        where a.subject = :subject and a.endedAt is null and p.archivedAt is null and p.publishedAt is null
        order by case when v.selectedTakeId is null then 0 else 1 end, v.dueAt nulls last, v.startMs
        """,
    )
    fun tasks(subject: String): List<ActorTask>

    @Query(
        value = """
        SELECT p.id AS project_id, p.title, review.line_id AS review_line_id, review.text AS review_text,
          (p.owner_subject <> :subject AND p.source_id IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM script_lines l JOIN line_versions v ON v.line_id=l.id AND v.version=l.current_version
            WHERE l.project_id=p.id AND v.required AND v.selected_take_id IS NULL
          )) AS ready_for_mix
        FROM projects p
        LEFT JOIN LATERAL (
          SELECT l.id AS line_id, v.text
          FROM script_lines l JOIN line_versions v ON v.line_id=l.id AND v.version=l.current_version
          WHERE l.project_id=p.id AND p.owner_subject=:subject AND EXISTS (
            SELECT 1 FROM voice_takes t WHERE t.line_id=l.id AND t.version=v.version
              AND (t.status='SUBMITTED' OR (t.status='ACCEPTED' AND v.selected_take_id IS NULL))
          )
          ORDER BY v.due_at NULLS LAST, v.start_ms, l.id LIMIT 1
        ) review ON true
        WHERE p.archived_at IS NULL AND p.published_at IS NULL AND (p.owner_subject=:subject OR EXISTS (
          SELECT 1 FROM assignments a WHERE a.project_id=p.id AND a.subject=:subject
            AND a.ended_at IS NULL AND a.character_id IS NULL
        ))
        ORDER BY p.title, p.id
        """,
        nativeQuery = true,
    )
    fun priorities(subject: String): List<ProjectPriority>
}

private const val VISIBLE_TAKE = """
    t.lineId = l.id and t.version = v.id.version
    and (t.subject = :subject or (p.ownerSubject = :subject and t.status <> 'DRAFT'))
"""

private const val RECORDING_STATE = """
    case
        when v.selectedTakeId is not null then voice.contracts.studio.RecordingState.READY
        when exists (select 1 from VoiceTakeEntity t where $VISIBLE_TAKE and t.status = 'SUBMITTED')
            then voice.contracts.studio.RecordingState.SUBMITTED
        when exists (select 1 from VoiceTakeEntity t where $VISIBLE_TAKE and t.status = 'ACCEPTED')
            then voice.contracts.studio.RecordingState.ACCEPTED
        when exists (select 1 from VoiceTakeEntity t where $VISIBLE_TAKE and t.status = 'DRAFT')
            then voice.contracts.studio.RecordingState.DRAFT
        when exists (select 1 from VoiceTakeEntity t where $VISIBLE_TAKE and t.status = 'RETURNED')
            then voice.contracts.studio.RecordingState.RETURNED
        else voice.contracts.studio.RecordingState.TO_RECORD
    end
"""

private const val SCRIPT_LINE_PROJECTION = """
    select new voice.contracts.studio.ScriptLine(
        l.id, v.id.version, v.sceneId, v.characterId, v.text, v.startMs, v.endMs, v.required, v.dueAt, v.selectedTakeId,
        case when exists (select 1 from AssignmentEntity a where a.characterId = v.characterId
            and a.subject = :subject and a.endedAt is null) then true else false end,
        $RECORDING_STATE)
    from ScriptLineEntity l join LineRevisionEntity v on v.id.lineId = l.id
    join Project p on p.id = l.projectId where l.projectId = :project
"""

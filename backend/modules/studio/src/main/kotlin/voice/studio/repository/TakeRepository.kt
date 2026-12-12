package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.studio.api.CurrentLineMaterial
import voice.studio.entity.VoiceTakeEntity
import java.util.UUID

internal interface TakeRepository : JpaRepository<VoiceTakeEntity, UUID> {
    fun existsByLineId(lineId: UUID): Boolean

    data class CurrentLine(val version: Int, val characterId: UUID, val startMs: Long, val endMs: Long)
    data class SelectedRow(val id: UUID, val assetId: UUID, val startMs: Long)

    @Query(
        value = """
        SELECT v.version,v.character_id,v.start_ms,v.end_ms FROM script_lines l JOIN line_versions v
        ON v.line_id=l.id AND v.version=l.current_version WHERE l.id=:line AND l.project_id=:project
        """,
        nativeQuery = true,
    )
    fun current(project: UUID, line: UUID): CurrentLine?

    @Query(
        """
        select t from VoiceTakeEntity t
        join ScriptLineEntity l on l.id = t.lineId
        join LineRevisionEntity v on v.id.lineId = t.lineId and v.id.version = t.version
        where l.projectId = :project and l.id = :line and (t.subject = :subject
            or (:owner = true and t.status <> 'DRAFT') or (:engineer = true and v.selectedTakeId = t.id))
        order by t.version desc, t.createdAt desc
        """,
    )
    fun visible(project: UUID, line: UUID, subject: String, owner: Boolean, engineer: Boolean): List<VoiceTakeEntity>

    @Query(
        """
        select count(t) > 0 from VoiceTakeEntity t where t.id = :take and t.subject = :subject
        and t.lineId = :line and t.version = :version and t.status = 'RETURNED'
        """,
    )
    fun isReturned(take: UUID, subject: String, line: UUID, version: Int): Boolean

    @Modifying
    @Query(
        """
        update VoiceTakeEntity t set t.status = 'SUBMITTED'
        where t.id = :take and t.lineId = :line and t.version = :version
          and t.subject = :subject and t.status = 'DRAFT'
        """,
    )
    fun submit(take: UUID, line: UUID, version: Int, subject: String): Int

    @Query(
        value = """
        WITH reviewed AS (
            UPDATE voice_takes SET status=:status WHERE id=:take AND line_id=:line AND version=:version
              AND status='SUBMITTED' RETURNING subject
        )
        SELECT subject FROM reviewed
        """,
        nativeQuery = true,
    )
    fun setReviewed(take: UUID, line: UUID, version: Int, status: String): String?

    @Query(
        """
        select count(t) > 0 from VoiceTakeEntity t
        where t.id = :take and t.lineId = :line and t.version = :version and t.status = 'ACCEPTED'
        """,
    )
    fun isAccepted(take: UUID, line: UUID, version: Int): Boolean

    @Query(
        """
        select v.text from LineRevisionEntity v join ScriptLineEntity l
            on l.id = v.id.lineId and l.currentVersion = v.id.version
        where l.projectId = :project and v.required and v.selectedTakeId is null order by v.startMs, l.id
        """,
    )
    fun unready(project: UUID): List<String>

    @Query(
        """
        select new voice.studio.api.CurrentLineMaterial(l.id,v.id.version,v.selectedTakeId)
        from ScriptLineEntity l join LineRevisionEntity v on v.id.lineId = l.id and v.id.version = l.currentVersion
        where l.projectId = :project order by v.startMs, l.id
        """,
    )
    fun currentLines(project: UUID): List<CurrentLineMaterial>

    @Query(
        value = """
        SELECT t.id,t.asset_id,v.start_ms FROM script_lines l
        JOIN line_versions v ON v.line_id=l.id AND v.version=l.current_version
        JOIN voice_takes t ON t.id=v.selected_take_id
        WHERE l.project_id=:project ORDER BY v.start_ms,l.id
        """,
        nativeQuery = true,
    )
    fun selected(project: UUID): List<SelectedRow>
}

package voice.studio.repository

import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import voice.contracts.studio.WorkspaceProject
import voice.studio.entity.Project
import java.util.UUID

internal interface ProjectMembershipRepository : Repository<Project, UUID> {
    @Query(
        """
        select count(a) > 0 from AssignmentEntity a
        where a.projectId = :projectId and a.characterId = :characterId and a.subject = :subject and a.endedAt is null
        """,
    )
    fun actor(projectId: UUID, characterId: UUID, subject: String): Boolean

    @Query(
        """
        select count(a) > 0 from AssignmentEntity a
        where a.projectId = :project and a.subject = :subject and a.endedAt is null
        and (:engineersOnly = false or a.characterId is null)
        """,
    )
    fun active(project: UUID, subject: String, engineersOnly: Boolean): Boolean

    @Query(
        value = """
        SELECT p.id,p.title,p.description,p.owner_subject,p.source_id,p.contest_id,p.revision,
               p.owner_subject=:subject AS owner,
               (p.owner_subject<>:subject AND EXISTS(SELECT 1 FROM assignments a WHERE a.project_id=p.id
                   AND a.subject=:subject AND a.ended_at IS NULL AND a.character_id IS NULL)) AS engineer,
               p.published_at IS NOT NULL AS published, p.archived_at IS NOT NULL AS archived
        FROM projects p WHERE p.owner_subject=:subject OR (p.archived_at IS NULL AND EXISTS(SELECT 1 FROM assignments a
            WHERE a.project_id=p.id AND a.subject=:subject AND a.ended_at IS NULL))
        ORDER BY p.title,p.id
        """,
        nativeQuery = true,
    )
    fun list(subject: String): List<WorkspaceProject>

    @Query("select distinct a.subject from AssignmentEntity a where a.projectId = :project and a.endedAt is null")
    fun members(project: UUID): List<String>

    @Query(
        value = """
        SELECT p.owner_subject FROM projects p WHERE p.id = :project AND p.archived_at IS NULL
        UNION
        SELECT a.subject FROM assignments a JOIN projects p ON p.id = a.project_id
        WHERE p.id = :project AND p.archived_at IS NULL AND a.ended_at IS NULL AND a.character_id IS NULL
        """,
        nativeQuery = true,
    )
    fun productionRecipients(project: UUID): List<String>

    @Query(
        value = """
        SELECT owner_subject FROM projects WHERE contest_id=:contest
        UNION
        SELECT a.subject FROM assignments a JOIN projects p ON p.id=a.project_id
        WHERE p.contest_id=:contest AND a.ended_at IS NULL
        """,
        nativeQuery = true,
    )
    fun contestParticipants(contest: UUID): List<String>

    data class Role(val subject: String, val role: String, val kind: String)

    @Query(
        value = """
        SELECT owner_subject AS subject,'Режиссёр' AS role,'DIRECTOR' AS kind FROM projects WHERE id=:project
        UNION
        SELECT a.subject,coalesce(c.name,'Звукорежиссёр'),CASE WHEN c.id IS NULL THEN 'ENGINEER' ELSE 'ACTOR' END
        FROM assignments a LEFT JOIN characters c ON c.id=a.character_id
        WHERE a.project_id=:project AND a.ended_at IS NULL
        UNION
        SELECT t.subject,c.name,'ACTOR' FROM script_lines l
        JOIN line_versions v ON v.line_id=l.id AND v.version=l.current_version
        JOIN voice_takes t ON t.id=v.selected_take_id JOIN characters c ON c.id=v.character_id
        WHERE l.project_id=:project
        """,
        nativeQuery = true,
    )
    fun roles(project: UUID): List<Role>
}

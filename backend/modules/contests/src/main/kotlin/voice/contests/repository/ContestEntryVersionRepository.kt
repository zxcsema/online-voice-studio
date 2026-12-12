package voice.contests.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.contests.entity.ContestEntryVersionEntity
import java.time.OffsetDateTime
import java.util.UUID

internal data class ContestEntryVersionRow(
    val id: UUID,
    val entryId: UUID,
    val projectId: UUID,
    val buildId: UUID,
    val version: Int,
    val current: Boolean,
    val withdrawn: Boolean,
    val title: String,
    val status: String,
    val note: String?,
    val decidedBy: String?,
    val decidedAt: OffsetDateTime?,
    val submittedAt: OffsetDateTime,
    val credits: String,
    val assetId: UUID,
)

internal interface ContestEntryVersionRepository : JpaRepository<ContestEntryVersionEntity, UUID> {
    fun findByEntryIdAndVersion(entryId: UUID, version: Int): ContestEntryVersionEntity?

    @Modifying
    @Query(
        value = """
        INSERT INTO entry_version_members (version_id, subject)
        SELECT DISTINCT v.id, credit ->> 'subject'
        FROM entry_versions v CROSS JOIN LATERAL jsonb_array_elements(v.credits) AS credit
        WHERE v.id=:id AND credit ->> 'subject' IS NOT NULL
        """,
        nativeQuery = true,
    )
    fun snapshotMembers(id: UUID): Int

    @Query(ENTRY_PROJECTION + " order by e.id, v.version desc")
    fun versions(contest: UUID): List<ContestEntryVersionRow>

    @Query(ENTRY_PROJECTION + " and e.projectId in :projects order by e.id, v.version desc")
    fun versionsForProjects(contest: UUID, projects: List<UUID>): List<ContestEntryVersionRow>

    @Query(
        value = """
        WITH updated AS (
            UPDATE entry_versions v SET status=:status,note=:note,decided_by=:subject,decided_at=now()
            FROM contest_entries e
            WHERE e.contest_id=:contest AND v.id=:version AND v.entry_id=e.id AND v.version=e.current_version
                AND NOT e.withdrawn AND v.status='SUBMITTED' RETURNING e.project_id
        )
        SELECT project_id FROM updated
        """,
        nativeQuery = true,
    )
    fun decide(contest: UUID, version: UUID, subject: String, status: String, note: String): UUID?
}

private const val ENTRY_PROJECTION = """
    select new voice.contests.repository.ContestEntryVersionRow(
        v.id, e.id, e.projectId, v.buildId, v.version,
        case when v.version = e.currentVersion then true else false end,
        e.withdrawn, v.title, v.status, v.note, v.decidedBy, v.decidedAt, v.submittedAt, v.credits, v.assetId)
    from ContestEntryEntity e join ContestEntryVersionEntity v on v.entryId = e.id
    where e.contestId = :contest
"""

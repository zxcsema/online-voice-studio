package voice.contests.repository

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import voice.contests.entity.ContestEntity
import java.util.UUID

internal interface ContestProgramRepository : Repository<ContestEntity, UUID> {
    data class ProgramRow(
        val sequenceNo: Int,
        val versionId: UUID,
        val title: String,
        val introSeconds: Int,
        val bufferSeconds: Int,
        val ratingSeconds: Int,
        val assetId: UUID,
    )

    @Query(
        value = """
        SELECT p.sequence_no,p.entry_version_id AS version_id,v.title,p.intro_seconds,p.buffer_seconds,p.rating_seconds,v.asset_id
        FROM contest_program p JOIN entry_versions v ON v.id=p.entry_version_id
        WHERE p.contest_id=:id ORDER BY p.sequence_no
        """,
        nativeQuery = true,
    )
    fun list(id: UUID): List<ProgramRow>

    @Query(
        value = """
        SELECT v.id FROM contest_entries e JOIN entry_versions v
            ON v.entry_id=e.id AND v.version=e.current_version
        WHERE e.contest_id=:id AND NOT e.withdrawn AND v.status='ADMITTED'
        """,
        nativeQuery = true,
    )
    fun eligible(id: UUID): List<UUID>

    @Query(
        value = """
        SELECT DISTINCT m.subject
        FROM contest_program p JOIN entry_version_members m ON m.version_id=p.entry_version_id
        WHERE p.contest_id=:id
        """,
        nativeQuery = true,
    )
    fun submittedMembers(id: UUID): List<String>

    @Modifying
    @Query(value = "DELETE FROM contest_program WHERE contest_id=:id", nativeQuery = true)
    fun clear(id: UUID): Int

    @Modifying
    @Query(
        value = """
        INSERT INTO contest_program(contest_id,sequence_no,entry_version_id,intro_seconds,buffer_seconds,rating_seconds)
        VALUES (:id,:sequence,:version,:intro,:buffer,:rating)
        """,
        nativeQuery = true,
    )
    fun insertSlot(id: UUID, sequence: Int, version: UUID, intro: Int, buffer: Int, rating: Int): Int
}

package voice.contests.repository

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import voice.contests.entity.PremiereVote
import voice.contests.entity.PremiereVoteId
import java.util.Optional
import java.util.UUID

internal interface PremiereVoteRepository : Repository<PremiereVote, PremiereVoteId> {
    fun findById(id: PremiereVoteId): Optional<PremiereVote>

    @Query(
        value = "SELECT EXISTS (SELECT 1 FROM entry_version_members WHERE version_id=:version AND subject=:subject)",
        nativeQuery = true,
    )
    fun isMember(version: UUID, subject: String): Boolean

    @Modifying
    @Query(
        value = """
        INSERT INTO premiere_votes (window_id, subject, acting_score, timing_score, sound_score)
        VALUES (:window, :subject, :acting, :timing, :sound)
        ON CONFLICT (window_id, subject) DO UPDATE SET
            acting_score=excluded.acting_score, timing_score=excluded.timing_score, sound_score=excluded.sound_score
        """,
        nativeQuery = true,
    )
    fun record(window: UUID, subject: String, acting: Short, timing: Short, sound: Short): Int

    interface ScoreTotals {
        val versionId: UUID
        val votes: Long
        val acting: Long
        val timing: Long
        val sound: Long
    }

    @Query(
        value = """
        SELECT w.id AS "versionId", count(*) AS votes, sum(v.acting_score) AS acting,
               sum(v.timing_score) AS timing, sum(v.sound_score) AS sound
        FROM premiere_windows w JOIN premiere_votes v ON v.window_id=w.id
        WHERE w.premiere_id=:id GROUP BY w.id
        """,
        nativeQuery = true,
    )
    fun totals(id: UUID): List<ScoreTotals>
}

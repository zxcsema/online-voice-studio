package voice.studio.repository

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import voice.contracts.studio.Audition
import voice.contracts.studio.MyAudition
import voice.studio.entity.AssignmentEntity
import java.util.UUID

internal interface TeamRepository : Repository<AssignmentEntity, UUID> {
    data class AuditionRef(val projectId: UUID, val characterId: UUID, val open: Boolean)
    data class Candidate(val id: UUID, val subject: String, val message: String, val assetId: UUID)
    data class CandidateRef(val subject: String, val characterId: UUID)

    @Query(
        value = AUDITION_PROJECTION +
            " WHERE a.open AND p.archived_at IS NULL AND p.published_at IS NULL ORDER BY p.title,c.name",
        nativeQuery = true,
    )
    fun openAuditions(subject: String): List<Audition>

    @Query(value = AUDITION_PROJECTION + " WHERE p.id=:project ORDER BY a.created_at DESC", nativeQuery = true)
    fun projectAuditions(project: UUID, subject: String): List<Audition>

    fun existsByCharacterIdAndEndedAtIsNull(characterId: UUID): Boolean

    @Query(value = "SELECT EXISTS(SELECT 1 FROM auditions WHERE character_id=:character AND open)", nativeQuery = true)
    fun hasOpenAudition(character: UUID): Boolean

    @Modifying
    @Query(
        value = "INSERT INTO auditions(id,character_id,brief,sample) VALUES (:id,:character,:brief,:sample)",
        nativeQuery = true,
    )
    fun open(id: UUID, character: UUID, brief: String, sample: String): Int

    @Modifying
    @Query(
        value = """
        UPDATE auditions a SET open=false FROM characters c
        WHERE a.character_id=c.id AND a.id=:audition AND c.project_id=:project
        """,
        nativeQuery = true,
    )
    fun close(project: UUID, audition: UUID): Int

    @Query(
        value = """
        SELECT c.project_id,c.id AS character_id,a.open FROM auditions a
        JOIN characters c ON c.id=a.character_id WHERE a.id=:id
        """,
        nativeQuery = true,
    )
    fun audition(id: UUID): AuditionRef?

    @Query(
        value = "SELECT EXISTS(SELECT 1 FROM audition_takes WHERE audition_id=:audition AND subject=:subject)",
        nativeQuery = true,
    )
    fun hasAuditionTake(audition: UUID, subject: String): Boolean

    @Modifying
    @Query(
        value = """
        INSERT INTO audition_takes(id,audition_id,subject,asset_id,message)
        VALUES (:id,:audition,:subject,:asset,:message)
        """,
        nativeQuery = true,
    )
    fun insertAuditionTake(id: UUID, audition: UUID, subject: String, asset: UUID, message: String): Int

    @Query(
        value = "SELECT id,subject,message,asset_id FROM audition_takes WHERE audition_id=:audition",
        nativeQuery = true,
    )
    fun candidates(audition: UUID): List<Candidate>

    @Query(
        value = """
        SELECT t.id, p.id AS project_id, p.title, c.name AS character,
               CASE
                   WHEN i.status = 'PENDING' AND p.published_at IS NOT NULL THEN 'CANCELLED'
                   WHEN i.status = 'PENDING' AND i.expires_at <= statement_timestamp() THEN 'EXPIRED'
                   WHEN i.status IS NOT NULL THEN i.status
                   WHEN a.open AND p.published_at IS NULL THEN 'SUBMITTED'
                   ELSE 'CLOSED'
               END AS status
        FROM audition_takes t
        JOIN auditions a ON a.id = t.audition_id
        JOIN characters c ON c.id = a.character_id
        JOIN projects p ON p.id = c.project_id
        LEFT JOIN LATERAL (
            SELECT status, expires_at FROM invitations
            WHERE audition_take_id = t.id ORDER BY created_at DESC, id DESC LIMIT 1
        ) i ON true
        WHERE t.subject = :subject AND p.archived_at IS NULL
        ORDER BY p.title, c.name, t.id
        """,
        nativeQuery = true,
    )
    fun myAuditions(subject: String): List<MyAudition>

    @Query(
        value = """
        SELECT t.subject,c.id AS character_id FROM audition_takes t JOIN auditions a ON a.id=t.audition_id
        JOIN characters c ON c.id=a.character_id WHERE t.id=:take AND c.project_id=:project
        """,
        nativeQuery = true,
    )
    fun candidate(project: UUID, take: UUID): CandidateRef?

    fun save(assignment: AssignmentEntity): AssignmentEntity

    @Modifying
    @Query(value = "UPDATE auditions SET open=false WHERE character_id=:character AND open", nativeQuery = true)
    fun closeAuditions(character: UUID): Int

    @Modifying
    @Query(
        value = """
        UPDATE assignments SET ended_at=now() WHERE id=:assignment AND project_id=:project AND ended_at IS NULL
            AND (subject=:subject OR :owner)
        """,
        nativeQuery = true,
    )
    fun end(project: UUID, assignment: UUID, subject: String, owner: Boolean): Int
}

private const val AUDITION_PROJECTION = """
    SELECT a.id,a.character_id,c.name AS character,p.id AS project_id,p.title,a.brief,a.sample,
           (a.open AND p.published_at IS NULL) AS open,
           p.owner_subject=:subject AS own,
           (p.owner_subject<>:subject AND p.excluded_subject IS DISTINCT FROM :subject AND a.open AND p.published_at IS NULL
              AND NOT EXISTS (SELECT 1 FROM assignments m WHERE m.character_id=c.id AND m.ended_at IS NULL)
              AND NOT EXISTS (SELECT 1 FROM audition_takes t WHERE t.audition_id=a.id AND t.subject=:subject)) AS can_apply
    FROM auditions a JOIN characters c ON c.id=a.character_id JOIN projects p ON p.id=c.project_id
"""

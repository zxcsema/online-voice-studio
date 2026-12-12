package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.studio.entity.InvitationEntity
import java.time.OffsetDateTime
import java.util.UUID

internal data class InvitationRow(
    val id: UUID,
    val projectId: UUID,
    val title: String,
    val character: String?,
    val subject: String,
    val expiresAt: OffsetDateTime,
    val status: String,
)

internal interface InvitationRepository : JpaRepository<InvitationEntity, UUID> {
    @Query(INVITATION_PROJECTION + " where i.subject = :subject order by i.createdAt desc")
    fun forSubject(subject: String): List<InvitationRow>

    @Query(INVITATION_PROJECTION + " where i.projectId = :project order by i.createdAt desc")
    fun forProject(project: UUID): List<InvitationRow>

    @Query(
        value = """
        SELECT EXISTS(SELECT 1 FROM invitations WHERE project_id=:project AND
            (character_id=CAST(:character AS uuid) OR (character_id IS NULL AND CAST(:character AS uuid) IS NULL AND subject=:target))
            AND status='PENDING' AND expires_at>statement_timestamp())
        """,
        nativeQuery = true,
    )
    fun hasPending(project: UUID, character: UUID?, target: String): Boolean

    fun findByIdAndSubject(id: UUID, subject: String): InvitationEntity?

    @Modifying
    @Query(
        value = "UPDATE invitations SET status=:status WHERE id=:id AND status='PENDING' AND expires_at>clock_timestamp()",
        nativeQuery = true,
    )
    fun answer(id: UUID, status: String): Int

    @Modifying
    @Query(
        value = """
        UPDATE invitations SET status = 'CANCELLED'
        WHERE id = :id AND project_id = :project AND status = 'PENDING' AND expires_at > clock_timestamp()
        """,
        nativeQuery = true,
    )
    fun cancel(project: UUID, id: UUID): Int
}

private const val INVITATION_PROJECTION = """
    select new voice.studio.repository.InvitationRow(i.id, i.projectId, p.title, c.name, i.subject, i.expiresAt,
        case
            when i.status = 'PENDING' and (p.archivedAt is not null or p.publishedAt is not null) then 'CANCELLED'
            when i.status = 'PENDING' and i.expiresAt <= function('statement_timestamp') then 'EXPIRED'
            else i.status
        end)
    from InvitationEntity i join Project p on p.id = i.projectId
    left join CharacterEntity c on c.id = i.characterId
"""

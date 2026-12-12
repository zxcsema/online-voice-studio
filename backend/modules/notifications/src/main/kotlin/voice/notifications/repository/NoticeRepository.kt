package voice.notifications.repository

import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.contracts.notifications.Notice
import voice.notifications.entity.NoticeEntity
import java.util.UUID

internal interface NoticeRepository : JpaRepository<NoticeEntity, UUID> {
    @Query(NOTICE_PROJECTION + " order by n.createdAt desc, n.id desc")
    fun findForSubject(subject: String, page: Pageable): Slice<Notice>

    @Query(NOTICE_PROJECTION + " and n.readAt is null order by n.createdAt desc, n.id desc")
    fun findUnread(subject: String, page: Pageable): List<Notice>

    @Modifying
    @Query(
        value = "UPDATE notices SET read_at=coalesce(read_at, now()) WHERE id=:id AND subject=:subject",
        nativeQuery = true,
    )
    fun markRead(subject: String, id: UUID): Int
}

private const val NOTICE_PROJECTION = """
    select new voice.contracts.notifications.Notice(n.id,n.message,n.target,n.createdAt,n.readAt)
    from NoticeEntity n where n.subject = :subject
"""

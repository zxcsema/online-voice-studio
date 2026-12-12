package voice.notifications.service

import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.notifications.Notice
import voice.contracts.notifications.NoticePage
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.notifications.api.NotificationSender
import voice.notifications.entity.NoticeEntity
import voice.notifications.repository.NoticeRepository
import java.util.UUID

private const val RECENT_UNREAD_LIMIT = 20
private const val NOTICE_PAGE_SIZE = 10

@Service
@Transactional(readOnly = true)
internal class NoticeService(private val repository: NoticeRepository) : NotificationSender {
    @Transactional
    override fun send(subject: String, message: String, target: String) {
        repository.save(NoticeEntity(subject, message, target))
    }

    fun list(subject: String, page: Int): NoticePage {
        if (page !in 0..Int.MAX_VALUE / NOTICE_PAGE_SIZE) invalid("Некорректный номер страницы уведомлений")

        val slice = repository.findForSubject(subject, PageRequest.of(page, NOTICE_PAGE_SIZE))
        return NoticePage(slice.content, slice.hasNext())
    }

    fun unread(subject: String): List<Notice> = repository.findUnread(subject, PageRequest.of(0, RECENT_UNREAD_LIMIT))

    @Transactional
    fun read(subject: String, id: UUID) {
        if (repository.markRead(subject, id) == 0) missing("Уведомление не найдено")
    }
}

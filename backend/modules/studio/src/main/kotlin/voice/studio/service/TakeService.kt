package voice.studio.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import voice.contracts.studio.TakeReview
import voice.contracts.studio.TakeReviewInput
import voice.contracts.studio.VoiceTake
import voice.contracts.web.conflict
import voice.contracts.web.forbidden
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.studio.entity.LineRevisionId
import voice.studio.entity.TakeReviewEntity
import voice.studio.entity.VoiceTakeEntity
import voice.studio.repository.LineRevisionRepository
import voice.studio.repository.TakeRepository
import voice.studio.repository.TakeReviewRepository
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class TakeService(
    private val repository: TakeRepository,
    private val revisions: LineRevisionRepository,
    private val reviewRepository: TakeReviewRepository,
    private val access: ProjectAccess,
    private val assets: MediaAssets,
    private val profiles: ProfileDirectory,
    private val notices: NotificationSender,
) {
    private fun line(project: UUID, line: UUID): TakeRepository.CurrentLine =
        repository.current(project, line) ?: missing("Реплика не найдена")

    fun list(project: UUID, line: UUID, subject: String): List<VoiceTake> {
        val context = access.view(project, subject)
        val current = line(project, line)
        val owner = context.ownerSubject == subject
        val engineer = access.engineer(context, subject)
        if (!owner && !engineer && !access.actor(project, current.characterId, subject)) missing("Реплика не найдена")

        val takes = repository.visible(project, line, subject, owner, engineer)
        if (takes.isEmpty()) return emptyList()

        val reviews = reviewRepository.findByTakeIdInOrderByCreatedAt(takes.map { checkNotNull(it.id) })
        val names = profiles.bySubjects(takes.map { it.subject } + reviews.map { it.reviewer })
        val reviewByTake = reviews.groupBy { it.takeId }

        return takes.map { take ->
            val history = reviewByTake[take.id].orEmpty().map {
                TakeReview(
                    it.status,
                    it.note,
                    it.timeMs,
                    names[it.reviewer]?.name ?: "Режиссёр",
                    checkNotNull(it.createdAt),
                )
            }
            VoiceTake(
                checkNotNull(take.id),
                take.version,
                take.subject,
                names[take.subject]?.name ?: "Участник",
                take.status,
                take.supersedes,
                assets.link(take.assetId, project),
                checkNotNull(take.createdAt),
                history,
            )
        }
    }

    @Transactional
    fun upload(project: UUID, line: UUID, subject: String, file: MultipartFile, previous: UUID?): UUID {
        access.requireEditable(access.view(project, subject, true))
        val current = line(project, line)
        if (!access.actor(project, current.characterId, subject)) forbidden("Реплика назначена другому исполнителю")
        if (previous != null && !repository.isReturned(previous, subject, line, current.version)) {
            invalid("Выберите возвращённый дубль текущей версии")
        }

        val asset = assets.upload(file, video = false, maxDurationMs = current.endMs - current.startMs + 1000)
        val draft = repository.save(VoiceTakeEntity(line, current.version, asset.id, subject, previous))
        return checkNotNull(draft.id)
    }

    @Transactional
    fun submit(project: UUID, line: UUID, take: UUID, subject: String) {
        val context = access.view(project, subject, true)
        access.requireEditable(context)
        val current = line(project, line)
        if (!access.actor(project, current.characterId, subject)) forbidden("Реплика назначена другому исполнителю")
        if (repository.submit(take, line, current.version, subject) == 0) {
            conflict("Можно отправить только собственный черновик текущей версии")
        }

        notices.send(context.ownerSubject, "Дубль отправлен на приёмку", "?project=$project&line=$line")
    }

    @Transactional
    fun review(project: UUID, line: UUID, take: UUID, subject: String, body: TakeReviewInput) {
        access.editor(project, subject)
        val current = line(project, line)
        val timeMs = body.timeMs
        if (!body.accept && (body.note.isBlank() || timeMs == null || timeMs !in current.startMs..current.endMs)) {
            invalid("Для возврата нужны замечание и таймкод внутри реплики")
        }

        val status = if (body.accept) "ACCEPTED" else "RETURNED"
        val actor = repository.setReviewed(take, line, current.version, status)
            ?: conflict("Можно проверить только отправленный дубль текущей версии")
        reviewRepository.save(TakeReviewEntity(take, subject, status, body.note.trim(), timeMs))
        if (body.accept) selectForMix(project, line, current.version, take)

        notices.send(
            actor,
            if (body.accept) "Дубль принят" else "Дубль возвращён на доработку",
            "?project=$project&line=$line",
        )
    }

    @Transactional
    fun select(project: UUID, line: UUID, take: UUID, subject: String) {
        access.editor(project, subject)
        val current = line(project, line)
        if (!repository.isAccepted(take, line, current.version)) {
            conflict("Для сведения нужен принятый дубль текущей версии")
        }

        selectForMix(project, line, current.version, take)
    }

    private fun selectForMix(project: UUID, line: UUID, version: Int, take: UUID) {
        val revision = revisions.findByIdOrNull(LineRevisionId(line, version)) ?: missing("Реплика не найдена")
        if (revision.selectedTakeId != take) {
            revision.selectedTakeId = take
            access.change(project)
        }
    }
}

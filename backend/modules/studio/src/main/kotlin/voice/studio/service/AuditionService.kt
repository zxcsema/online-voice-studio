package voice.studio.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import voice.contracts.studio.Audition
import voice.contracts.studio.AuditionInput
import voice.contracts.studio.AuditionTake
import voice.contracts.studio.MyAudition
import voice.contracts.web.conflict
import voice.contracts.web.forbidden
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.studio.repository.CharacterRepository
import voice.studio.repository.TeamRepository
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class AuditionService(
    private val repository: TeamRepository,
    private val characters: CharacterRepository,
    private val access: ProjectAccess,
    private val profiles: ProfileDirectory,
    private val assets: MediaAssets,
    private val notices: NotificationSender,
) {
    fun openAuditions(subject: String): List<Audition> = repository.openAuditions(subject)

    fun projectAuditions(project: UUID, subject: String): List<Audition> {
        access.owner(project, subject)
        return repository.projectAuditions(project, subject)
    }

    @Transactional
    fun open(project: UUID, character: UUID, subject: String, body: AuditionInput): UUID {
        access.editor(project, subject)
        if (!characters.existsByIdAndProjectId(character, project)) missing("Персонаж не найден")
        if (repository.existsByCharacterIdAndEndedAtIsNull(character)) conflict("У персонажа уже есть исполнитель")
        if (repository.hasOpenAudition(character)) conflict("Пробы уже открыты")

        val id = UUID.randomUUID()
        repository.open(id, character, body.brief.trim(), body.sample.trim())
        return id
    }

    @Transactional
    fun close(project: UUID, audition: UUID, subject: String) {
        access.editor(project, subject)
        if (repository.close(project, audition) == 0) missing("Пробы не найдены")
    }

    private fun audition(id: UUID) = repository.audition(id) ?: missing("Пробы не найдены")

    @Transactional
    fun submit(id: UUID, subject: String, file: MultipartFile, message: String): UUID {
        val ref = audition(id)
        val project = access.project(ref.projectId, true)
        access.requireEditable(project)
        if (subject == project.ownerSubject || subject == project.excludedSubject) forbidden("Вам недоступны эти пробы")
        if (!audition(id).open ||
            repository.existsByCharacterIdAndEndedAtIsNull(ref.characterId)
        ) {
            conflict("Пробы закрыты")
        }
        if (message.length > 1000) invalid("Сообщение должно содержать до 1000 символов")
        if (repository.hasAuditionTake(id, subject)) conflict("Проба уже отправлена")

        val asset = assets.upload(file, video = false)
        val take = UUID.randomUUID()
        repository.insertAuditionTake(take, id, subject, asset.id, message.trim())

        notices.send(project.ownerSubject, "Получена аудиопроба", "?project=${project.id}&section=team")
        return take
    }

    fun candidates(id: UUID, subject: String): List<AuditionTake> {
        val ref = audition(id)
        access.owner(ref.projectId, subject)

        val candidates = repository.candidates(id)
        val names = profiles.bySubjects(candidates.map { it.subject })

        return candidates.map {
            AuditionTake(it.id, it.subject, names[it.subject]?.name ?: "Кандидат", it.message, assets.link(it.assetId, ref.projectId))
        }.sortedWith(compareBy(AuditionTake::name, { it.id.toString() }))
    }

    fun mine(subject: String): List<MyAudition> = repository.myAuditions(subject)
}

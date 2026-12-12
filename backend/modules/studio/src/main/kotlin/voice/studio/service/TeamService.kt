package voice.studio.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.studio.Invitation
import voice.contracts.studio.InvitationInput
import voice.contracts.web.conflict
import voice.contracts.web.forbidden
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.notifications.api.NotificationSender
import voice.studio.api.ProjectContext
import voice.studio.entity.AssignmentEntity
import voice.studio.entity.InvitationEntity
import voice.studio.repository.CharacterRepository
import voice.studio.repository.InvitationRepository
import voice.studio.repository.InvitationRow
import voice.studio.repository.TeamRepository
import java.time.Instant
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class TeamService(
    private val repository: TeamRepository,
    private val characters: CharacterRepository,
    private val invitationRepository: InvitationRepository,
    private val access: ProjectAccess,
    private val profiles: ProfileDirectory,
    private val notices: NotificationSender,
) {
    fun invitations(subject: String): List<Invitation> = invitationViews(invitationRepository.forSubject(subject))

    fun projectInvitations(project: UUID, subject: String): List<Invitation> {
        access.owner(project, subject)
        return invitationViews(invitationRepository.forProject(project))
    }

    private fun invitationViews(rows: List<InvitationRow>): List<Invitation> {
        val names = profiles.bySubjects(rows.map { it.subject })
        return rows.map {
            Invitation(
                it.id,
                it.projectId,
                it.title,
                it.character,
                names[it.subject]?.name ?: "Участник",
                it.expiresAt,
                it.status,
            )
        }
    }

    @Transactional
    fun invite(id: UUID, subject: String, body: InvitationInput): UUID {
        val project = access.editor(id, subject)
        if (body.expiresAt.toInstant() <= Instant.now()) invalid("Срок ответа должен быть в будущем")

        val candidate = body.auditionTakeId?.let { repository.candidate(id, it) ?: missing("Проба не найдена") }
        val target =
            candidate?.subject ?: profiles.byUsername(body.username ?: invalid("Укажите имя пользователя")).subject
        val character = candidate?.characterId ?: body.characterId

        requireEligibleMember(project, target)
        if (character != null) {
            if (!characters.existsByIdAndProjectId(character, id)) missing("Персонаж не найден")
            if (repository.existsByCharacterIdAndEndedAtIsNull(character)) {
                conflict("Сначала завершите действующее назначение")
            }
        } else if (access.engineer(project, target)) {
            conflict("У пользователя уже есть права на сведение")
        }
        if (invitationRepository.hasPending(id, character, target)) conflict("Уже есть предложение, ожидающее ответа")

        val invitation = invitationRepository.save(
            InvitationEntity(id, character, target, body.auditionTakeId, body.expiresAt),
        )
        val key = checkNotNull(invitation.id)

        notices.send(
            target,
            if (character == null) "Приглашение на сведение" else "Предложение роли",
            "?section=invitations&invitation=$key",
        )
        return key
    }

    @Transactional
    fun answer(id: UUID, subject: String, accept: Boolean) {
        val invitation = invitationRepository.findByIdAndSubject(id, subject) ?: missing("Приглашение не найдено")
        val project = access.project(invitation.projectId, true)
        access.requireEditable(project)
        if (accept) requireEligibleMember(project, subject)
        if (invitationRepository.answer(id, if (accept) "ACCEPTED" else "DECLINED") == 0) {
            conflict("Срок ответа истёк или приглашение закрыто")
        }
        if (accept) {
            val character = invitation.characterId
            if (character != null && repository.existsByCharacterIdAndEndedAtIsNull(character)) {
                conflict("Роль уже занята")
            }
            repository.save(AssignmentEntity(project.id, character, subject))
            if (character != null) repository.closeAuditions(character)
        }

        notices.send(
            project.ownerSubject,
            if (accept) "Приглашение принято" else "От приглашения отказались",
            "?project=${project.id}&section=team",
        )
    }

    @Transactional
    fun end(project: UUID, assignment: UUID, subject: String) {
        val context = access.view(project, subject, true)
        access.requireEditable(context)
        if (repository.end(project, assignment, subject, context.ownerSubject == subject) == 0) {
            missing("Действующее назначение не найдено")
        }
    }

    @Transactional
    fun cancel(project: UUID, invitation: UUID, subject: String) {
        access.editor(project, subject)
        if (invitationRepository.cancel(project, invitation) == 0) missing("Ожидающее приглашение не найдено")
    }

    private fun requireEligibleMember(project: ProjectContext, subject: String) {
        if (subject == project.ownerSubject) forbidden("Режиссёр не может назначить себя на роль в своём проекте")
        if (subject == project.excludedSubject) forbidden("Организатор не может участвовать в командах своего конкурса")
    }
}

package voice.contests.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import voice.contests.entity.PremiereVoteId
import voice.contests.repository.ContestRepository
import voice.contests.repository.PremiereRepository
import voice.contests.repository.PremiereVoteRepository
import voice.contests.repository.PremiereWindowRepository
import voice.contracts.contests.PremiereStatus
import voice.contracts.contests.VoteInput
import voice.contracts.web.forbidden
import voice.contracts.web.missing
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class PremiereVoting(
    private val contests: ContestRepository,
    private val premieres: PremiereRepository,
    private val windows: PremiereWindowRepository,
    private val votes: PremiereVoteRepository,
) {
    fun mine(windowId: UUID, subject: String): VoteInput? =
        votes.findById(PremiereVoteId(windowId, subject)).orElse(null)?.let {
            VoteInput(
                it.actingScore.toInt().toBigDecimal(),
                it.timingScore.toInt().toBigDecimal(),
                it.soundScore.toInt().toBigDecimal(),
            )
        }

    @Transactional
    fun vote(windowId: UUID, subject: String, body: VoteInput): VoteInput {
        val premiereId = windows.premiereId(windowId) ?: missing("Окно оценки не найдено")
        // The broadcast controller takes this same lock before opening, pausing or closing the window.
        contests.findForUpdate(premiereId) ?: missing("Премьера не найдена")
        val window = windows.findLocked(windowId) ?: missing("Окно оценки не найдено")
        val premiere = premieres.findByIdOrNull(premiereId) ?: missing("Премьера не найдена")

        val now = premieres.serverTime()
        val opensAt = window.opensAt
        val closesAt = window.closesAt
        if (premiere.status != PremiereStatus.RUNNING || window.status != "OPEN" ||
            opensAt == null || closesAt == null || now < opensAt || now >= closesAt
        ) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Окно оценки закрыто или поставлено на паузу").apply {
                this.body.setProperty("code", "WINDOW_CLOSED")
                this.body.setProperty("nextAction", "Дождитесь открытого окна оценки")
            }
        }
        if (votes.isMember(windowId, subject)) forbidden("Нельзя оценить работу своей команды")

        votes.record(
            windowId,
            subject,
            body.actingScore.shortValueExact(),
            body.timingScore.shortValueExact(),
            body.soundScore.shortValueExact(),
        )
        return body
    }
}

package voice.contests.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.entity.PremiereCommandEntity
import voice.contests.entity.PremiereEntity
import voice.contests.repository.PremiereCommandRepository
import voice.contests.repository.PremiereRepository
import voice.contracts.contests.PremiereAction
import voice.contracts.contests.PremiereCommandView
import voice.contracts.web.conflict
import voice.contracts.web.missing
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class PremiereCommands(
    private val contests: ContestService,
    private val premieres: PremiereRepository,
    private val commands: PremiereCommandRepository,
) {
    @Transactional
    fun submit(id: UUID, subject: String, action: PremiereAction): PremiereCommandView {
        val contest = contests.own(id, subject, true)
        if (contest.status !in setOf("OPEN", "PROGRAM")) conflict("Премьера недоступна для управления")
        if (action == PremiereAction.START && contest.status != "PROGRAM") {
            conflict("Сначала утвердите программу премьеры")
        }

        if (premieres.findByIdOrNull(id) == null) {
            if (action != PremiereAction.CANCEL) conflict("Сначала утвердите программу премьеры")
            premieres.save(PremiereEntity(id))
        }
        val command = PremiereCommandEntity(id, subject, action, premieres.serverTime())
        return commands.save(command).view()
    }

    fun find(id: UUID, subject: String): PremiereCommandView =
        commands.findByIdAndSubject(id, subject)?.view() ?: missing("Команда не найдена")
}

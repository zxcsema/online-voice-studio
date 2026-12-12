package voice.contests.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.entity.PremiereEntity
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.ContestRepository
import voice.contests.repository.PremiereRepository
import voice.contracts.contests.ProgramInput
import voice.contracts.contests.ProgramItem
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ContestProgramService(
    private val contests: ContestRepository,
    private val programs: ContestProgramRepository,
    private val premieres: PremiereRepository,
    private val assets: MediaAssets,
) {
    fun list(id: UUID): List<ProgramItem> {
        val program = programs.list(id)
        val media = assets.getAll(program.map { it.assetId })

        return program.map {
            ProgramItem(
                it.sequenceNo,
                it.versionId,
                it.title,
                it.introSeconds,
                it.bufferSeconds,
                it.ratingSeconds,
                media.getValue(it.assetId).durationMs,
            )
        }
    }

    @Transactional
    fun save(id: UUID, subject: String, body: ProgramInput) {
        val contest = contests.findForUpdate(id)?.takeIf { it.organizer == subject } ?: missing("Конкурс не найден")
        if (contest.status != "OPEN" ||
            contest.accepting()
        ) {
            conflict("Программу можно составлять после завершения приёма")
        }

        val selected = body.slots.map { it.versionId }
        val distinct = selected.toSet()
        if (distinct.size != selected.size || !programs.eligible(id).toSet().containsAll(distinct)) {
            invalid("Укажите разные допущенные текущие версии заявок")
        }

        programs.clear(id)
        body.slots.forEachIndexed { index, slot ->
            programs.insertSlot(
                id,
                index + 1,
                slot.versionId,
                slot.introSeconds,
                slot.bufferSeconds,
                slot.ratingSeconds,
            )
        }

        if (body.approve) {
            contest.status = "PROGRAM"
            premieres.save(PremiereEntity(id))
        }
    }
}

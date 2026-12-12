package voice.contests.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.PremiereVoteRepository
import voice.contests.repository.PremiereVoteRepository.ScoreTotals
import voice.contracts.contests.PremiereResult
import voice.contracts.web.conflict
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class PremiereResults(
    private val contests: ContestService,
    private val program: ContestProgramRepository,
    private val votes: PremiereVoteRepository,
    private val media: MediaAssets,
) {
    fun results(id: UUID): List<PremiereResult> {
        val contest = contests.get(id)
        if (contest.status == "DRAFT") missing("Премьера ещё не опубликована")
        if (contest.status != "FINISHED") conflict("Итоги доступны после завершения премьеры")

        val entries = program.list(id)
        val scores = votes.totals(id).associateBy { it.versionId }
        val ranked = scores.values.sortedWith { a, b -> compare(b, a) }
        var rank = 0
        val places = ranked.mapIndexed { index, score ->
            if (index == 0 || compare(score, ranked[index - 1]) != 0) rank = index + 1
            score.versionId to rank
        }.toMap()

        return entries.map { entry ->
            val score = scores[entry.versionId]
            PremiereResult(
                entry.versionId,
                entry.title,
                places[entry.versionId],
                score?.votes ?: 0,
                score?.let { mean(it.acting, it.votes) },
                score?.let { mean(it.timing, it.votes) },
                score?.let { mean(it.sound, it.votes) },
                score?.let { mean(total(it), it.votes * 3) },
                media.link(entry.assetId),
            )
        }.sortedBy { it.rank ?: Int.MAX_VALUE }
    }

    private fun total(score: ScoreTotals) = score.acting + score.timing + score.sound

    private fun mean(sum: Long, size: Long): BigDecimal =
        sum.toBigDecimal().divide(size.toBigDecimal(), 2, RoundingMode.HALF_UP)

    private fun compare(left: ScoreTotals, right: ScoreTotals): Int =
        (total(left).toBigInteger() * right.votes.toBigInteger())
            .compareTo(total(right).toBigInteger() * left.votes.toBigInteger())
}

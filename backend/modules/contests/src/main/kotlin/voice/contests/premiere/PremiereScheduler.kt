package voice.contests.premiere

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import voice.contests.repository.PremiereRepository
import voice.contests.service.PremiereClock

@Component
@ConditionalOnProperty(name = ["studio.premiere.clock.enabled"], matchIfMissing = true)
internal class PremiereScheduler(private val premieres: PremiereRepository, private val clock: PremiereClock) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = 500)
    fun tick() {
        for (id in premieres.due()) {
            runCatching { clock.tick(id) }.onFailure { logger.warn("Не удалось обновить премьеру {}", id, it) }
        }
    }
}

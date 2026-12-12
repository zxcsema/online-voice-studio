package voice.contests.messaging

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = ["studio.premiere.delivery.enabled"], matchIfMissing = true)
internal class HlsOutbox(private val queue: HlsQueue) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = 750)
    fun flush() {
        runCatching {
            repeat(10) { if (!queue.dispatch()) return }
        }.onFailure { logger.warn("Не удалось передать задание HLS", it) }
    }
}

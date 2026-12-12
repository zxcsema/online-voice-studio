package voice.production.messaging

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

private const val DISPATCH_INTERVAL_MS = 750L
private const val DISPATCH_BATCH_SIZE = 20

@Component
@ConditionalOnProperty(name = ["studio.production.delivery.enabled"], matchIfMissing = true)
internal class MediaOutbox(private val queue: MediaQueue) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelay = DISPATCH_INTERVAL_MS)
    fun flush() {
        runCatching {
            repeat(DISPATCH_BATCH_SIZE) { if (!queue.dispatch()) return }
        }.onFailure { logger.warn("Не удалось передать задание сборки в Kafka", it) }
    }
}

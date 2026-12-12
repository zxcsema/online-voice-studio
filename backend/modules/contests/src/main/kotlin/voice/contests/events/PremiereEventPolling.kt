package voice.contests.events

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import voice.contests.repository.PremiereRepository

@Component
@ConditionalOnProperty(name = ["studio.premiere.events.enabled"], matchIfMissing = true)
internal class PremiereEventPolling(
    private val premieres: PremiereRepository,
    private val events: PremiereEvents,
) {
    @Scheduled(fixedDelay = 900)
    fun refresh() = events.sendUpdates(premieres)

    @Scheduled(fixedDelay = 15_000)
    fun heartbeat() = events.heartbeat()
}

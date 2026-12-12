package voice.production.events

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val CONNECTION_TIMEOUT_MS = 60_000L
private const val HEARTBEAT_INTERVAL_MS = 15_000L
private const val REFRESH_EVENT = "refresh"
private const val REFRESH_DATA = "builds"

@Component
class BuildSignals {
    private val listeners = ConcurrentHashMap<UUID, MutableSet<SseEmitter>>()

    fun subscribe(project: UUID): SseEmitter {
        val emitter = SseEmitter(CONNECTION_TIMEOUT_MS)
        val remove = {
            listeners.computeIfPresent(project) { _, set ->
                set.apply { remove(emitter) }.takeUnless { it.isEmpty() }
            }
            Unit
        }
        listeners.compute(project) { _, set -> (set ?: ConcurrentHashMap.newKeySet()).apply { add(emitter) } }
        emitter.onCompletion(remove)
        emitter.onError { remove() }
        emitter.onTimeout {
            emitter.complete()
            remove()
        }
        emitter.send(SseEmitter.event().name(REFRESH_EVENT).data(REFRESH_DATA))
        return emitter
    }

    fun changed(project: UUID) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                listeners[project]?.forEach { send(it, SseEmitter.event().name(REFRESH_EVENT).data(REFRESH_DATA)) }
            }
        })
    }

    @Scheduled(fixedDelay = HEARTBEAT_INTERVAL_MS)
    fun heartbeat() {
        listeners.values.forEach { set -> set.forEach { send(it, SseEmitter.event().comment("heartbeat")) } }
    }

    private fun send(emitter: SseEmitter, event: SseEmitter.SseEventBuilder) {
        runCatching { emitter.send(event) }.onFailure { emitter.completeWithError(it) }
    }
}

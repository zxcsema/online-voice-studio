package voice.contests.events

import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import voice.contests.repository.PremiereRepository
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Component
internal class PremiereEvents {
    private val listeners = ConcurrentHashMap<UUID, ConcurrentHashMap<SseEmitter, Long>>()

    fun subscribe(id: UUID): SseEmitter {
        val emitter = SseEmitter(45_000L)
        val remove = {
            listeners.computeIfPresent(id) { _, set ->
                set.apply { remove(emitter) }.takeUnless { it.isEmpty() }
            }
            Unit
        }
        listeners.compute(id) { _, set ->
            (set ?: ConcurrentHashMap()).apply { put(emitter, Long.MIN_VALUE) }
        }
        emitter.onCompletion(remove)
        emitter.onError { remove() }
        emitter.onTimeout {
            remove()
            emitter.complete()
        }
        return emitter
    }

    fun sendUpdates(premieres: PremiereRepository) {
        if (listeners.isEmpty()) return
        val states = premieres.findAllById(listeners.keys.toList()).associate { it.id to it.revision }
        listeners.forEach { (id, set) ->
            val revision = states[id] ?: -1
            set.forEach { (emitter, known) ->
                if (known != revision) {
                    send(emitter, SseEmitter.event().name("refresh").data(revision))
                    set.replace(emitter, known, revision)
                }
            }
        }
    }

    fun heartbeat() {
        listeners.values.forEach { set ->
            set.keys.forEach { send(it, SseEmitter.event().comment("heartbeat")) }
        }
    }

    private fun send(emitter: SseEmitter, event: SseEmitter.SseEventBuilder) {
        runCatching { emitter.send(event) }.onFailure { emitter.completeWithError(it) }
    }
}

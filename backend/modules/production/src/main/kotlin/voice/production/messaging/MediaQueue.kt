package voice.production.messaging

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import voice.contracts.production.BUILD_COMPLETED_PERCENT
import voice.contracts.production.BuildStatus
import voice.contracts.production.MAX_RUNNING_BUILD_PERCENT
import voice.contracts.production.MEDIA_COMMANDS
import voice.contracts.production.MEDIA_EVENTS
import voice.contracts.production.MEDIA_SCHEMA_VERSION
import voice.contracts.production.MediaCommand
import voice.contracts.production.MediaCommandType
import voice.contracts.production.MediaEvent
import voice.contracts.production.MediaEventType
import voice.media.api.MediaAssets
import voice.media.api.MediaContentTypes
import voice.notifications.api.NotificationSender
import voice.production.events.BuildSignals
import voice.production.repository.BuildRepository
import voice.production.repository.MediaMessageRepository
import voice.studio.api.StudioProjects
import java.util.concurrent.TimeUnit

private const val KAFKA_PUBLISH_TIMEOUT_SECONDS = 10L
private const val MEDIA_EVENTS_GROUP = "studio-api"

@Component
internal class MediaQueue(
    private val messages: MediaMessageRepository,
    private val builds: BuildRepository,
    private val mapper: ObjectMapper,
    private val kafka: KafkaTemplate<String, String>,
    private val signals: BuildSignals,
    private val assets: MediaAssets,
    private val access: StudioProjects,
    private val notices: NotificationSender,
) {
    fun enqueue(command: MediaCommand) {
        messages.enqueue(command.messageId, command.jobId, mapper.writeValueAsString(command))
    }

    @Transactional
    fun dispatch(): Boolean {
        val record = messages.nextForDispatch() ?: return false
        val command = mapper.readValue(record.payload, MediaCommand::class.java)

        kafka.send(MEDIA_COMMANDS, command.jobId.toString(), record.payload)
            .get(KAFKA_PUBLISH_TIMEOUT_SECONDS, TimeUnit.SECONDS)

        if (command.type == MediaCommandType.BUILD_REQUESTED) {
            val build = builds.findForUpdate(command.jobId)
            if (build?.status == BuildStatus.ACCEPTED) {
                build.status = BuildStatus.QUEUED

                signals.changed(build.projectId)
            }
        }

        messages.delete(record)
        return true
    }

    @Transactional
    @KafkaListener(topics = [MEDIA_EVENTS], groupId = MEDIA_EVENTS_GROUP)
    fun receive(payload: String) {
        val event = mapper.readValue(payload, MediaEvent::class.java)
        if (event.schemaVersion != MEDIA_SCHEMA_VERSION || messages.registerEvent(event.messageId) == 0) return

        val build = builds.findForUpdate(event.jobId) ?: return
        if (build.status.terminal) return

        val message = when (event.type) {
            MediaEventType.BUILD_PROGRESS -> {
                build.status = BuildStatus.PROCESSING
                val progress = (event.progress ?: 0).coerceIn(0, MAX_RUNNING_BUILD_PERCENT)
                build.progress = maxOf(build.progress, progress)
                null
            }
            MediaEventType.BUILD_READY -> {
                val result = requireNotNull(event.result)
                val asset = assets.record(
                    event.jobId,
                    result.objectKey,
                    MediaContentTypes.MP4,
                    result.sizeBytes,
                    result.durationMs,
                )

                build.status = BuildStatus.READY
                build.progress = BUILD_COMPLETED_PERCENT
                build.resultId = asset.id
                "Сборка готова к просмотру"
            }
            MediaEventType.BUILD_FAILED -> {
                build.status = BuildStatus.FAILED
                build.error = event.reason
                "Сборка завершилась с ошибкой"
            }
            MediaEventType.UNKNOWN -> return
        }

        if (message != null) {
            access.productionRecipients(build.projectId).forEach {
                notices.send(it, message, "?project=${build.projectId}&section=builds&build=${event.jobId}")
            }
        }

        signals.changed(build.projectId)
    }
}

package voice.contests.messaging

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.data.repository.findByIdOrNull
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contests.repository.ContestProgramRepository
import voice.contests.repository.ContestRepository
import voice.contests.repository.PremierePreparationRepository
import voice.contests.repository.PremiereRepository
import voice.contracts.contests.HLS_COMMANDS
import voice.contracts.contests.HLS_EVENTS
import voice.contracts.contests.HlsPrepared
import voice.contracts.contests.PremiereStatus
import voice.contracts.contests.PrepareHls
import voice.media.api.MediaAssets
import java.util.concurrent.TimeUnit

@Service
internal class HlsQueue(
    private val jobs: PremierePreparationRepository,
    private val programs: ContestProgramRepository,
    private val contests: ContestRepository,
    private val premieres: PremiereRepository,
    private val media: MediaAssets,
    private val kafka: KafkaTemplate<String, String>,
    private val mapper: ObjectMapper,
) {
    @Transactional
    fun dispatch(): Boolean {
        val job = jobs.nextForDispatch() ?: return false
        val slot = programs.list(job.premiereId).first { it.versionId == job.versionId }
        val command = PrepareHls(
            job.attempt,
            job.premiereId,
            job.versionId,
            media.get(slot.assetId).objectKey,
            slot.introSeconds,
            slot.bufferSeconds,
            slot.ratingSeconds,
        )

        kafka.send(HLS_COMMANDS, job.premiereId.toString(), mapper.writeValueAsString(command))
            .get(10, TimeUnit.SECONDS)
        job.status = "PROCESSING"
        return true
    }

    @Transactional
    @KafkaListener(topics = [HLS_EVENTS], groupId = "studio-hls-api")
    fun receive(payload: String) {
        val event = mapper.readValue(payload, HlsPrepared::class.java)
        contests.findForUpdate(event.premiereId) ?: return
        val premiere = premieres.findByIdOrNull(event.premiereId) ?: return
        if (premiere.status != PremiereStatus.WAITING) return

        val job = jobs.findLocked(event.versionId) ?: return
        if (job.premiereId != event.premiereId || job.attempt != event.attempt ||
            job.status !in setOf("QUEUED", "PROCESSING")
        ) return

        if (event.segments.isNullOrEmpty()) {
            job.status = "FAILED"
            job.error = event.error ?: "Подготовка HLS завершилась ошибкой"
        } else {
            job.status = "READY"
            job.manifest = mapper.writeValueAsString(event.segments)
        }
        premiere.revision += 1
    }
}

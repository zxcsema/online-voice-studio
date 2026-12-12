package voice.media.service

import org.slf4j.LoggerFactory
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import org.springframework.web.server.ResponseStatusException
import voice.contracts.media.MediaLink
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.Asset
import voice.media.api.MediaAssets
import voice.media.api.ObjectStore
import voice.media.api.StorageFullException
import voice.media.repository.MediaAssetRepository
import java.nio.file.Files
import java.util.UUID

private const val MAX_VIDEO_UPLOAD_MIB = 500
private const val MAX_AUDIO_UPLOAD_MIB = 20
private const val BYTES_PER_MIB = 1_048_576L
private const val DEFAULT_MAX_DURATION_MS = 600_000L
private const val UPLOADS_PREFIX = "uploads"

@Service
@Transactional(readOnly = true)
internal class MediaAssetService(
    private val repository: MediaAssetRepository,
    private val storage: ObjectStore,
    private val probe: MediaProbe,
    private val tickets: ProjectMediaTickets,
) : MediaAssets {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun get(id: UUID): Asset = repository.findByIdOrNull(id)?.toAsset() ?: missing("Файл не найден")

    override fun getAll(ids: Collection<UUID>): Map<UUID, Asset> =
        repository.findAllById(ids).associate { it.id to it.toAsset() }

    override fun link(id: UUID, project: UUID?): MediaLink {
        val asset = get(id)
        val url = if (project == null) storage.browserUrl(asset.objectKey) else tickets.url(project, id)
        return MediaLink(id, asset.durationMs, url)
    }

    @Transactional
    override fun upload(file: MultipartFile, video: Boolean, maxDurationMs: Long?): Asset {
        val maxSize = if (video) MAX_VIDEO_UPLOAD_MIB else MAX_AUDIO_UPLOAD_MIB
        if (file.isEmpty || file.size > maxSize * BYTES_PER_MIB) {
            invalid("Размер файла должен быть от 1 байта до ${maxSize} МиБ")
        }

        val path = Files.createTempFile("studio-upload-", ".media")
        try {
            file.transferTo(path)
            val (type, duration) = probe.inspect(path, video)
            if (duration > (maxDurationMs ?: DEFAULT_MAX_DURATION_MS)) {
                invalid("Длительность файла превышает допустимый предел")
            }
            val id = UUID.randomUUID()
            val key = "$UPLOADS_PREFIX/$id"
            try {
                storage.store(key, path, type)
            } catch (failure: StorageFullException) {
                throw ResponseStatusException(HttpStatus.INSUFFICIENT_STORAGE, failure.message)
            }
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                    override fun afterCompletion(status: Int) {
                        if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                            runCatching { storage.remove(key) }
                                .onFailure { logger.warn("Could not remove rolled-back asset {}", id, it) }
                        }
                    }
                })
            }
            return record(id, key, type, file.size, duration)
        } finally {
            Files.deleteIfExists(path)
        }
    }

    @Transactional
    override fun record(id: UUID, key: String, type: String, size: Long, duration: Long): Asset {
        repository.insertOnce(id, key, type, size, duration)
        return get(id)
    }
}

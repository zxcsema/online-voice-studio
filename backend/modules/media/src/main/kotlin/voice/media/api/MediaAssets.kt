package voice.media.api

import org.springframework.web.multipart.MultipartFile
import voice.contracts.media.MediaLink
import java.util.UUID

interface MediaAssets {
    fun get(id: UUID): Asset
    fun getAll(ids: Collection<UUID>): Map<UUID, Asset>
    fun link(id: UUID, project: UUID? = null): MediaLink
    fun upload(file: MultipartFile, video: Boolean, maxDurationMs: Long? = null): Asset
    fun record(id: UUID, key: String, type: String, size: Long, duration: Long): Asset
}

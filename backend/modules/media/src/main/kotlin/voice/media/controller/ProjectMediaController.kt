package voice.media.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpRange
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.media.api.ObjectStore
import voice.media.api.ProjectMediaAccess
import voice.media.service.ProjectMediaTickets
import java.util.UUID

@RestController
internal class ProjectMediaController(
    private val tickets: ProjectMediaTickets,
    private val access: ProjectMediaAccess,
    private val assets: MediaAssets,
    private val storage: ObjectStore,
) {
    @GetMapping("/api/public/project-media/{project}/{id}")
    fun media(
        @PathVariable project: UUID,
        @PathVariable id: UUID,
        @RequestParam expires: Long,
        @RequestParam ticket: String,
        @RequestHeader(HttpHeaders.RANGE, required = false) range: String?,
        request: HttpServletRequest,
    ): ResponseEntity<StreamingResponseBody> {
        if (!tickets.valid(project, id, expires, ticket) || !access.isActive(project)) missing("Файл не найден")
        val asset = assets.get(id)
        val size = asset.sizeBytes
        val bounds = try {
            if (range == null) {
                0L until size
            } else {
                val bytes = HttpRange.parseRanges(range).singleOrNull() ?: return unsatisfied(size)
                bytes.getRangeStart(size)..bytes.getRangeEnd(size)
            }
        } catch (_: IllegalArgumentException) {
            return unsatisfied(size)
        }
        if (bounds.isEmpty() || bounds.first !in 0 until size) return unsatisfied(size)

        val length = bounds.last - bounds.first + 1
        val status = if (range == null) HttpStatus.OK else HttpStatus.PARTIAL_CONTENT
        val response = ResponseEntity.status(status)
            .header(HttpHeaders.ACCEPT_RANGES, "bytes")
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .contentType(MediaType.parseMediaType(asset.contentType))
            .contentLength(length)
        if (range != null) response.header(HttpHeaders.CONTENT_RANGE, "bytes ${bounds.first}-${bounds.last}/$size")
        if (request.method == "HEAD") return response.build()

        return response.body(StreamingResponseBody { output ->
            storage.open(asset.objectKey, bounds.first, length).use { it.copyTo(output) }
        })
    }

    private fun unsatisfied(size: Long): ResponseEntity<StreamingResponseBody> =
        ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
            .header(HttpHeaders.CONTENT_RANGE, "bytes */$size")
            .build()
}

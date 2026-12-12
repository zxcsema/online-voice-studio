package voice.contests.premiere

import org.springframework.stereotype.Component
import voice.contests.entity.PremiereEntity
import voice.media.api.LiveStorage
import java.util.Locale
import java.util.UUID

@Component
internal class LivePlaylist(private val storage: LiveStorage) {
    fun url(id: UUID) = storage.liveUrl("$id/index.m3u8")

    fun publish(premiere: PremiereEntity, timeline: PremiereTimeline, position: Long, ended: Boolean = false) {
        val last = timeline.segmentAt(position)
        if (last <= premiere.publishedSegment && !ended) return
        val first = (last - 5).coerceAtLeast(0)
        val segments = timeline.segments
        val target = (segments.maxOf { it.durationMs } + 999) / 1000
        val prefix = premiere.id.toString()

        for (index in maxOf(first, premiere.publishedSegment + 1)..last) {
            storage.publishSegment(segments[index].key, "$prefix/$index.ts")
        }
        val playlist = buildString {
            appendLine("#EXTM3U")
            appendLine("#EXT-X-VERSION:6")
            appendLine("#EXT-X-INDEPENDENT-SEGMENTS")
            appendLine("#EXT-X-TARGETDURATION:$target")
            appendLine("#EXT-X-MEDIA-SEQUENCE:$first")
            appendLine("#EXT-X-DISCONTINUITY-SEQUENCE:${segments[first].discontinuitiesBefore}")
            for (index in first..last) {
                val segment = segments[index]
                if (segment.discontinuity) appendLine("#EXT-X-DISCONTINUITY")
                appendLine(String.format(Locale.ROOT, "#EXTINF:%.3f,", segment.durationMs / 1_000.0))
                appendLine("$index.ts")
            }
            if (ended) appendLine("#EXT-X-ENDLIST")
        }
        storage.publishPlaylist("$prefix/index.m3u8", playlist)
        premiere.publishedSegment = last
    }
}

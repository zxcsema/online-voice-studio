package voice.production.service

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import voice.contracts.production.*
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.production.MAX_EXTRA_TRACK_NAME_LENGTH
import voice.production.entity.ExtraTrackEntity
import voice.production.entity.MixVersionEntity
import voice.production.entity.MixVersionId
import voice.production.repository.ExtraTrackRepository
import voice.production.repository.MixVersionRepository
import voice.studio.api.RecordingMaterials
import voice.studio.api.SceneInterval
import voice.studio.api.StudioProjects
import java.util.UUID

private const val NO_MIX_VERSION = 0

@Service
@Transactional(readOnly = true)
internal class MixService(
    private val versions: MixVersionRepository,
    private val extraTracks: ExtraTrackRepository,
    private val mapper: ObjectMapper,
    private val access: StudioProjects,
    private val assets: MediaAssets,
    private val takes: RecordingMaterials,
) {
    private data class Track(
        val id: UUID,
        val assetId: UUID,
        val name: String,
        val durationMs: Long,
        val startMs: Long,
        val extra: Boolean,
    ) {
        fun effectiveSettings(settings: TrackSettings?): TrackSettings {
            val configured = settings ?: TrackSettings(id, startMs)
            return configured.copy(trimEndMs = configured.trimEndMs ?: durationMs)
        }
    }

    private fun saved(project: UUID): MixVersionEntity? = versions.findFirstByIdProjectIdOrderByIdVersionDesc(project)

    private fun tracks(project: UUID): List<Track> {
        val voices = takes.selected(project).map {
            Track(it.id, it.assetId, "Дубль на ${it.startMs} мс", it.durationMs, it.startMs, false)
        }

        val extra = extraTracks.findAllByProjectIdOrderByNameAscIdAsc(project)
        val media = assets.getAll(extra.map { it.assetId })
        return voices + extra.map {
            Track(checkNotNull(it.id), it.assetId, it.name, media.getValue(it.assetId).durationMs, 0, true)
        }
    }

    private fun settings(mix: MixVersionEntity?): Map<UUID, TrackSettings> =
        mix?.let { mapper.readValue(it.settings, MixInput::class.java).tracks.associateBy(TrackSettings::trackId) }
            ?: emptyMap()

    fun view(project: UUID, subject: String): Mix {
        access.mixer(project, subject)

        val saved = saved(project)
        val settings = settings(saved)

        return Mix(
            saved?.id?.version ?: NO_MIX_VERSION,
            tracks(project).map {
                MixTrack(
                    it.id,
                    it.name,
                    assets.link(it.assetId, project),
                    settings[it.id] ?: TrackSettings(it.id, it.startMs),
                    it.extra,
                )
            },
        )
    }

    @Transactional
    fun save(project: UUID, subject: String, body: MixInput): Int {
        val context = access.mixer(project, subject, true)
        val duration = context.sourceId?.let { assets.get(it).durationMs } ?: conflict("Загрузите исходное видео")
        val tracks = tracks(project).associateBy { it.id }
        val requestedSettings = body.tracks.associateBy(TrackSettings::trackId)
        if (requestedSettings.size != body.tracks.size) invalid("Дорожка указана несколько раз")

        for (settings in body.tracks) {
            val track = tracks[settings.trackId] ?: invalid("Дорожка отсутствует в текущем сведении")
            val end = settings.trimEndMs ?: track.durationMs
            if (!settings.gain.isFinite() || settings.offsetMs >= duration || end > track.durationMs ||
                end <= settings.trimStartMs
            ) {
                invalid("Проверьте громкость, позицию и обрезку дорожки «${track.name}»")
            }
        }

        val previous = saved(project)
        val savedSettings = settings(previous)
        val unchanged = tracks.values.all { track ->
            track.effectiveSettings(savedSettings[track.id]) == track.effectiveSettings(requestedSettings[track.id])
        }
        if (unchanged) return previous?.id?.version ?: NO_MIX_VERSION

        val version = (previous?.id?.version ?: NO_MIX_VERSION) + 1
        versions.save(MixVersionEntity(MixVersionId(project, version), mapper.writeValueAsString(body)))
        access.change(project)
        return version
    }

    @Transactional
    fun add(project: UUID, subject: String, name: String, file: MultipartFile): UUID {
        access.mixer(project, subject, true)
        if (name.isBlank() || name.length > MAX_EXTRA_TRACK_NAME_LENGTH) {
            invalid("Введите название дорожки до $MAX_EXTRA_TRACK_NAME_LENGTH символов")
        }

        val asset = assets.upload(file, video = false)
        val track = extraTracks.save(ExtraTrackEntity(project, asset.id, name.trim()))
        access.change(project)
        return checkNotNull(track.id)
    }

    @Transactional
    fun remove(project: UUID, subject: String, id: UUID) {
        access.mixer(project, subject, true)
        if (extraTracks.remove(project, id) == 0) missing("Дополнительная дорожка не найдена")
        access.change(project)
    }

    fun snapshot(project: UUID, source: UUID, revision: Long, scene: UUID?): BuildSnapshot {
        val asset = assets.get(source)
        val interval = if (scene == null) {
            SceneInterval(0, asset.durationMs)
        } else {
            takes.sceneInterval(project, scene) ?: missing("Сцена для предпросмотра не найдена")
        }

        val saved = saved(project)
        val settings = settings(saved)
        val rendered = tracks(project).mapNotNull { track ->
            val trackSettings = settings[track.id] ?: TrackSettings(track.id, track.startMs)
            val offset = trackSettings.offsetMs
            val firstSample = trackSettings.trimStartMs
            val lastSample = trackSettings.trimEndMs ?: track.durationMs
            val start = maxOf(offset, interval.startMs)
            val end = minOf(offset + lastSample - firstSample, interval.endMs)
            if (start >= end) {
                null
            } else {
                RenderTrack(
                    assets.get(track.assetId).objectKey,
                    start - interval.startMs,
                    trackSettings.gain,
                    firstSample + start - offset,
                    firstSample + end - offset,
                    track.id,
                )
            }
        }

        if (rendered.size > MAX_MIX_TRACKS) conflict("Для одной сборки доступно до $MAX_MIX_TRACKS дорожек")
        return BuildSnapshot(
            source, asset.objectKey, revision, saved?.id?.version ?: NO_MIX_VERSION,
            interval.startMs, interval.endMs, rendered, scene != null,
            takes.currentLines(project).map { SnapshotLine(it.lineId, it.version, it.selectedTakeId) },
        )
    }
}

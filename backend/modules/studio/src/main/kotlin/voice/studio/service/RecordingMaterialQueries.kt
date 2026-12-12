package voice.studio.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.media.api.MediaAssets
import voice.studio.api.RecordingMaterials
import voice.studio.api.SelectedTake
import voice.studio.repository.SceneRepository
import voice.studio.repository.TakeRepository
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class RecordingMaterialQueries(
    private val takes: TakeRepository,
    private val scenes: SceneRepository,
    private val assets: MediaAssets,
) : RecordingMaterials {
    override fun unready(project: UUID) = takes.unready(project)

    override fun currentLines(project: UUID) = takes.currentLines(project)

    override fun sceneInterval(project: UUID, scene: UUID) = scenes.interval(project, scene)

    override fun selected(project: UUID): List<SelectedTake> {
        val selected = takes.selected(project)
        val media = assets.getAll(selected.map { it.assetId })

        return selected.map { SelectedTake(it.id, it.assetId, it.startMs, media.getValue(it.assetId).durationMs) }
    }
}

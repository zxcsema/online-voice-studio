package voice.studio.api

import java.util.UUID

interface RecordingMaterials {
    fun unready(project: UUID): List<String>
    fun selected(project: UUID): List<SelectedTake>
    fun currentLines(project: UUID): List<CurrentLineMaterial>
    fun sceneInterval(project: UUID, scene: UUID): SceneInterval?
}

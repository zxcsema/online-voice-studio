package voice.studio.service

import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile
import voice.contracts.studio.CharacterInput
import voice.contracts.studio.LineInput
import voice.contracts.studio.SceneInput
import voice.contracts.studio.ScriptImportRequest
import voice.contracts.studio.ScriptImportResult
import voice.contracts.studio.SourceVersion
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.studio.api.ProjectContext
import voice.studio.entity.CharacterEntity
import voice.studio.entity.LineRevisionEntity
import voice.studio.entity.LineRevisionId
import voice.studio.entity.ProjectSourceEntity
import voice.studio.entity.ProjectSourceId
import voice.studio.entity.SceneEntity
import voice.studio.entity.ScriptLineEntity
import voice.studio.repository.CharacterRepository
import voice.studio.repository.LineRevisionRepository
import voice.studio.repository.ProjectRepository
import voice.studio.repository.ProjectSourceRepository
import voice.studio.repository.SceneRepository
import voice.studio.repository.ScriptRepository
import voice.studio.repository.TakeRepository
import java.util.UUID

@Service
@Transactional
internal class ScriptCommands(
    private val script: ScriptRepository,
    private val scenes: SceneRepository,
    private val characters: CharacterRepository,
    private val revisions: LineRevisionRepository,
    private val sources: ProjectSourceRepository,
    private val projects: ProjectRepository,
    private val access: ProjectAccess,
    private val assets: MediaAssets,
    private val notices: NotificationSender,
    private val takes: TakeRepository,
    private val importer: ScriptImporter,
) {
    fun source(id: UUID, subject: String, file: MultipartFile): SourceVersion {
        val project = access.editor(id, subject)
        if (project.contestId != null) conflict("В конкурсном проекте зафиксирован общий исходник")

        val asset = assets.upload(file, video = true)
        ensureSourceDuration(id, asset.durationMs)

        val version = (sources.findFirstByIdProjectIdOrderByIdVersionDesc(id)?.id?.version ?: 0) + 1
        sources.save(ProjectSourceEntity(ProjectSourceId(id, version), asset.id))
        replaceSource(project, asset.id)
        return SourceVersion(version, asset.id, asset.durationMs)
    }

    fun selectSource(id: UUID, subject: String, assetId: UUID) {
        val project = access.editor(id, subject)
        if (project.contestId != null) conflict("В конкурсном проекте зафиксирован общий исходник")
        if (assetId == project.sourceId) return
        if (!sources.existsByIdProjectIdAndAssetId(id, assetId)) missing("Версия исходника не найдена")
        ensureSourceDuration(id, assets.get(assetId).durationMs)

        replaceSource(project, assetId)
    }

    private fun replaceSource(project: ProjectContext, assetId: UUID) {
        projects.setSource(project.id, assetId)
        val reset = revisions.resetSelections(project.id)
        val message = if (reset > 0) "Исходник изменился. Режиссёр должен снова выбрать дубли для сведения"
            else "В проекте обновилось исходное видео"
        changed(project, message)
    }

    private fun ensureSourceDuration(id: UUID, duration: Long) {
        if (scenes.existsByProjectIdAndEndMsGreaterThan(id, duration)) conflict("Исходник короче существующей сцены")
    }

    fun scene(id: UUID, subject: String, sceneId: UUID?, body: SceneInput): UUID {
        val project = access.editor(id, subject)
        val duration = sourceDuration(project)
        if (body.startMs < 0 || body.endMs <= body.startMs || body.endMs > duration) {
            invalid("Интервал сцены должен помещаться в исходное видео")
        }

        val name = body.name.trim()
        val scene = if (sceneId == null) {
            scenes.save(SceneEntity(id, name, body.startMs, body.endMs))
        } else {
            val current = scenes.findByIdAndProjectId(sceneId, id) ?: missing("Сцена не найдена")
            if (current.name == name && current.startMs == body.startMs && current.endMs == body.endMs) {
                return sceneId
            }
            if (revisions.hasLineOutside(id, sceneId, body.startMs, body.endMs)) {
                conflict("В новый интервал не помещаются текущие реплики")
            }
            current.name = name
            current.startMs = body.startMs
            current.endMs = body.endMs
            current
        }

        changed(project, "В проекте изменились сцены")
        return checkNotNull(scene.id)
    }

    fun character(id: UUID, subject: String, characterId: UUID?, body: CharacterInput): UUID {
        val project = access.editor(id, subject)
        val name = body.name.trim()
        val description = body.description.trim()
        val character = if (characterId == null) {
            characters.save(CharacterEntity(id, name, description))
        } else {
            val current = characters.findByIdAndProjectId(characterId, id) ?: missing("Персонаж не найден")
            if (current.name == name && current.description == description) return characterId

            current.name = name
            current.description = description
            current
        }

        changed(project, "В проекте изменились персонажи")
        return checkNotNull(character.id)
    }

    fun line(id: UUID, subject: String, lineId: UUID?, body: LineInput): UUID {
        val project = access.editor(id, subject)
        if (body.startMs < 0 || body.endMs <= body.startMs) invalid("Укажите корректный интервал реплики")
        if (
            !scenes.containsInterval(id, body.sceneId, body.startMs, body.endMs) ||
            !characters.existsByIdAndProjectId(body.characterId, id)
        ) {
            invalid("Реплика должна помещаться в сцену, а персонаж принадлежать проекту")
        }

        val text = body.text.trim()
        val line = if (lineId == null) {
            script.save(ScriptLineEntity(id))
        } else {
            val existing = script.findByIdAndProjectId(lineId, id) ?: missing("Реплика не найдена")
            val current = revisions.findByIdOrNull(LineRevisionId(lineId, existing.currentVersion))
                ?: missing("Реплика не найдена")
            if (
                body.sceneId == current.sceneId &&
                body.characterId == current.characterId &&
                text == current.text &&
                body.startMs == current.startMs &&
                body.endMs == current.endMs &&
                body.required == current.required
            ) {
                if (body.dueAt?.toInstant() != current.dueAt?.toInstant()) {
                    current.dueAt = body.dueAt
                    notifyTeam(project, "В проекте изменился срок записи реплики", "&line=$lineId")
                }
                return lineId
            }
            existing.currentVersion += 1
            existing
        }

        val key = saveRevision(line, body)
        changed(project, "В проекте появилась новая версия реплики", "&line=$key")
        return key
    }

    fun removeLine(id: UUID, lineId: UUID, subject: String) {
        val project = access.editor(id, subject)
        val line = script.findByIdAndProjectId(lineId, id) ?: missing("Реплика не найдена")
        if (takes.existsByLineId(lineId)) conflict("У реплики есть дубли. Её история сохранена в проекте")
        script.delete(line)
        changed(project, "Из проекта удалена реплика")
    }

    fun removeScene(id: UUID, sceneId: UUID, subject: String) {
        val project = access.editor(id, subject)
        val scene = scenes.findByIdAndProjectId(sceneId, id) ?: missing("Сцена не найдена")
        if (revisions.existsBySceneId(sceneId)) conflict("Сначала освободите сцену от реплик")
        scenes.delete(scene)
        changed(project, "Из проекта удалена сцена")
    }

    private fun saveRevision(line: ScriptLineEntity, body: LineInput): UUID {
        val key = checkNotNull(line.id)
        revisions.save(
            LineRevisionEntity(
                LineRevisionId(key, line.currentVersion),
                body.sceneId,
                body.characterId,
                body.text.trim(),
                body.startMs,
                body.endMs,
                body.required,
                body.dueAt,
            ),
        )

        return key
    }

    fun importScript(id: UUID, subject: String, request: ScriptImportRequest): ScriptImportResult {
        val project = access.editor(id, subject)
        if (request.projectRevision != project.revision) {
            conflict("Проект изменился после открытия черновика. Обновите проект и повторите проверку сценария")
        }

        val duration = project.sourceId?.let { assets.get(it).durationMs }
        val result = importer.importScript(id, subject, request.script, duration)
        if (result.charactersAdded > 0 || result.scenes > 0) {
            changed(project, "В проект импортирован сценарий")
        }
        return result
    }

    private fun sourceDuration(project: ProjectContext): Long =
        project.sourceId?.let { assets.get(it).durationMs } ?: conflict("Сначала загрузите исходное видео")

    private fun changed(project: ProjectContext, message: String, suffix: String = "") {
        access.change(project.id)
        notifyTeam(project, message, suffix)
    }

    private fun notifyTeam(project: ProjectContext, message: String, suffix: String) {
        access.recipients(project).filterNot { it == project.ownerSubject }.forEach {
            notices.send(it, message, "?project=${project.id}$suffix")
        }
    }
}

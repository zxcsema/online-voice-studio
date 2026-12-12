package voice.studio.service

import org.springframework.stereotype.Component
import voice.contracts.studio.ImportLine
import voice.contracts.studio.MAX_SCRIPT_LINES
import voice.contracts.studio.ScriptDocument
import voice.contracts.studio.ScriptImportResult
import voice.contracts.studio.ScriptLine
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.studio.entity.CharacterEntity
import voice.studio.entity.LineRevisionEntity
import voice.studio.entity.LineRevisionId
import voice.studio.entity.SceneEntity
import voice.studio.entity.ScriptLineEntity
import voice.studio.repository.CharacterRepository
import voice.studio.repository.LineRevisionRepository
import voice.studio.repository.SceneRepository
import voice.studio.repository.ScriptRepository
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class ScriptImporter(
    private val script: ScriptRepository,
    private val scenes: SceneRepository,
    private val characters: CharacterRepository,
    private val revisions: LineRevisionRepository,
) {
    fun importScript(project: UUID, subject: String, document: ScriptDocument, duration: Long?): ScriptImportResult {
        validateDocument(document)

        val existing = script.characters(project).associate { it.name to it.id }
        val characterIds = document.characters.associate { character ->
            val name = character.name.trim()
            val id = existing[name] ?: characters.save(CharacterEntity(project, name, character.description.trim())).id
            character.key to checkNotNull(id)
        }

        val reused = document.characters.count { it.name.trim() in existing }
        val result = ScriptImportResult(
            scenes = 0, charactersAdded = characterIds.size - reused, charactersReused = reused, lines = 0,
        )
        if (document.scenes.isEmpty()) return result

        val sourceDuration = duration ?: conflict("Сначала загрузите исходное видео")
        val known = existingScenes(project, subject)
        var addedScenes = 0
        var addedLines = 0

        for ((index, scene) in document.scenes.withIndex()) {
            val start = checkNotNull(scene.startMs).toLong()
            val end = checkNotNull(scene.endMs).toLong()
            val name = scene.name.trim()
            if (start < 0 || end <= start || end > sourceDuration) {
                invalid("Сцена ${index + 1} «$name» должна помещаться в исходное видео")
            }

            val lines = scene.lines.mapIndexed { lineIndex, line ->
                val label = "Сцена ${index + 1}, реплика ${lineIndex + 1}"
                importLine(line, label, characterIds, start, end, scene.dueAt ?: document.dueAt)
            }
            val signature = SceneSignature(name, start, end, lines)
            if (!known.add(signature)) continue

            val saved = scenes.save(SceneEntity(project, name, start, end))
            saveLines(project, checkNotNull(saved.id), lines)
            addedScenes++
            addedLines += lines.size
        }
        return result.copy(scenes = addedScenes, lines = addedLines)
    }

    private fun saveLines(project: UUID, sceneId: UUID, lines: List<LineContent>) {
        for (line in lines) {
            val saved = script.save(ScriptLineEntity(project))
            val revision = LineRevisionId(checkNotNull(saved.id), saved.currentVersion)
            revisions.save(line.revision(revision, sceneId))
        }
    }

    private fun validateDocument(document: ScriptDocument) {
        if (document.characters.isEmpty() && document.scenes.isEmpty()) invalid("Сценарий пуст")
        if (document.characters.distinctBy { it.key }.size != document.characters.size) {
            invalid("Ключи персонажей должны быть уникальными")
        }
        if (document.characters.distinctBy { it.name.trim() }.size != document.characters.size) {
            invalid("Имена персонажей должны быть уникальными")
        }
        if (document.scenes.sumOf { it.lines.size } > MAX_SCRIPT_LINES) {
            invalid("В одном файле должно быть не более $MAX_SCRIPT_LINES реплик")
        }
    }

    private fun existingScenes(project: UUID, subject: String): MutableSet<SceneSignature> {
        val lines = script.lines(project, subject).groupBy(ScriptLine::sceneId) {
            LineContent(it.characterId, it.text, it.startMs, it.endMs, it.required, it.dueAt?.toInstant())
        }
        return script.scenes(project).mapTo(mutableSetOf()) {
            SceneSignature(it.name, it.startMs, it.endMs, lines[it.id].orEmpty())
        }
    }

    private fun importLine(
        line: ImportLine,
        label: String,
        characters: Map<String, UUID>,
        sceneStart: Long,
        sceneEnd: Long,
        deadline: OffsetDateTime?,
    ): LineContent {
        val character = characters[line.character] ?: invalid("$label: неизвестный персонаж «${line.character}»")
        val start = checkNotNull(line.startMs).toLong()
        val end = checkNotNull(line.endMs).toLong()
        if (start < sceneStart || end > sceneEnd || end <= start) invalid("$label: реплика должна помещаться в сцену")

        return LineContent(character, line.text.trim(), start, end, line.required, (line.dueAt ?: deadline)?.toInstant())
    }

    // Порядок реплик в JSON не важен для сравнения, количество одинаковых реплик важно.
    private data class SceneSignature(
        val name: String,
        val start: Long,
        val end: Long,
        val counts: Map<LineContent, Int>,
    ) {
        constructor(name: String, start: Long, end: Long, lines: List<LineContent>) :
            this(name, start, end, lines.groupingBy { it }.eachCount())
    }

    private data class LineContent(
        val character: UUID,
        val text: String,
        val start: Long,
        val end: Long,
        val required: Boolean,
        val dueAt: Instant?,
    ) {
        fun revision(id: LineRevisionId, sceneId: UUID) =
            LineRevisionEntity(id, sceneId, character, text, start, end, required, dueAt?.atOffset(ZoneOffset.UTC))
    }
}

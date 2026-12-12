package voice.studio.service

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.studio.ActorTask
import voice.contracts.studio.Character
import voice.contracts.studio.Member
import voice.contracts.studio.ProjectPriority
import voice.contracts.studio.ProjectProgress
import voice.contracts.studio.ScriptLine
import voice.contracts.studio.SourceVersion
import voice.contracts.studio.Workspace
import voice.contracts.studio.WorkspaceProject
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.media.api.MediaAssets
import voice.studio.repository.ProjectSourceRepository
import voice.studio.repository.ScriptRepository
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ScriptQueries(
    private val repository: ScriptRepository,
    private val sources: ProjectSourceRepository,
    private val access: ProjectAccess,
    private val assets: MediaAssets,
    private val profiles: ProfileDirectory,
) {
    fun workspace(id: UUID, subject: String): Workspace {
        val project = access.view(id, subject)
        val owner = project.ownerSubject == subject
        val engineer = access.engineer(project, subject)
        val crew = owner || engineer
        val lines = repository.lines(id, subject).filter { crew || it.assigned }
        val allScenes = repository.scenes(id)
        val assignedScenes = lines.map { it.sceneId }.toSet()
        val characters = repository.characters(id).filter { crew || it.actorSubject == subject }
        val members = if (crew) repository.members(id) else emptyList()
        val names = profiles.bySubjects(characters.mapNotNull { it.actorSubject } + members.map { it.subject })

        val versions = if (crew) sources.findAllByIdProjectIdOrderByIdVersionDesc(id) else emptyList()
        val media = assets.getAll(versions.map { it.assetId })

        val header = WorkspaceProject(
            project.id, project.title, project.description, project.ownerSubject, project.sourceId,
            project.contestId, project.revision, owner, engineer, project.publishedAt != null, archived = false,
        )
        return Workspace(
            header,
            versions.map { SourceVersion(it.id.version, it.assetId, media.getValue(it.assetId).durationMs) },
            project.sourceId?.takeIf { crew || lines.isNotEmpty() }?.let { assets.link(it, id) },
            allScenes.filter { crew || it.id in assignedScenes }.map { scene ->
                if (crew) scene else {
                    val required = lines.filter { it.sceneId == scene.id && it.required }
                    scene.copy(total = required.size, ready = required.count { it.selectedTakeId != null })
                }
            },
            characters.map { Character(it.id, it.name, it.description, names[it.actorSubject]?.name) },
            lines,
            members.map {
                Member(
                    it.id,
                    it.subject,
                    names[it.subject]?.name ?: "Участник",
                    it.characterId,
                    it.character,
                )
            }
                .sortedWith(compareBy<Member> { it.name }.thenBy(nullsLast()) { it.character }),
            ProjectProgress(allScenes.sumOf { it.total }, allScenes.sumOf { it.ready }),
        )
    }

    fun history(id: UUID, line: UUID, subject: String): List<ScriptLine> {
        val project = access.view(id, subject)
        val crew = project.ownerSubject == subject || access.engineer(project, subject)
        return repository.history(id, subject, line).filter { crew || it.assigned }
            .ifEmpty { missing("Реплика не найдена") }
    }

    fun tasks(subject: String): List<ActorTask> = repository.tasks(subject)

    fun priorities(subject: String): List<ProjectPriority> = repository.priorities(subject)
}

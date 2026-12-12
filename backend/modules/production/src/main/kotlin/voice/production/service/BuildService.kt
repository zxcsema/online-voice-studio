package voice.production.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.core.type.TypeReference
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.contracts.production.BuildDecision
import voice.contracts.production.BuildInput
import voice.contracts.production.BuildReviewDecision
import voice.contracts.production.BuildSnapshot
import voice.contracts.production.BuildStatus
import voice.contracts.production.BuildView
import voice.contracts.production.MediaCommand
import voice.contracts.production.MediaCommandType
import voice.contracts.studio.Credit
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.media.api.MediaAssets
import voice.notifications.api.NotificationSender
import voice.production.MAX_BUILD_REQUEST_KEY_LENGTH
import voice.production.api.ApprovedBuild
import voice.production.api.ApprovedBuilds
import voice.production.entity.BuildEntity
import voice.production.events.BuildSignals
import voice.production.messaging.MediaQueue
import voice.production.repository.BuildRepository
import voice.studio.api.ProjectContext
import voice.studio.api.RecordingMaterials
import voice.studio.api.StudioProjects
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

private const val MAX_UNREADY_LINES_IN_ERROR = 8
private const val MAX_LINE_TEXT_IN_ERROR = 70

@Service
@Transactional(readOnly = true)
internal class BuildService(
    private val repository: BuildRepository,
    private val mapper: ObjectMapper,
    private val assets: MediaAssets,
    private val access: StudioProjects,
    private val mixes: MixService,
    private val takes: RecordingMaterials,
    private val queue: MediaQueue,
    private val signals: BuildSignals,
    private val notices: NotificationSender,
) : ApprovedBuilds {
    private fun find(id: UUID): BuildEntity = repository.findByIdOrNull(id) ?: missing("Сборка не найдена")

    private fun projectId(id: UUID): UUID = repository.findProjectId(id) ?: missing("Сборка не найдена")

    private fun locked(id: UUID): BuildEntity = repository.findForUpdate(id) ?: missing("Сборка не найдена")

    private fun snapshot(build: BuildEntity) = mapper.readValue(build.snapshot, BuildSnapshot::class.java)

    private fun credits(build: BuildEntity): List<Credit> =
        build.credits?.let { mapper.readValue(it, object : TypeReference<List<Credit>>() {}) }
            ?: access.credits(build.projectId, build.engineerSubject)

    private fun view(build: BuildEntity, project: ProjectContext) = BuildView(
        checkNotNull(build.id),
        build.projectId,
        build.status,
        build.progress,
        build.revision,
        snapshot(build).preview,
        build.revision == project.revision,
        build.decision,
        build.note,
        build.error,
        build.resultId?.let { assets.link(it, project.id) },
        checkNotNull(build.createdAt),
        build.engineerSubject != null,
    )

    fun list(project: UUID, subject: String): List<BuildView> {
        val context = access.production(project, subject)
        return repository.findAllByProjectIdOrderByCreatedAtDesc(project).map { view(it, context) }
    }

    fun get(id: UUID, subject: String): BuildView {
        val build = find(id)
        val project = access.production(build.projectId, subject)
        return view(build, project)
    }

    override fun approved(projectId: UUID, projectRevision: Long, buildId: UUID): ApprovedBuild {
        val build = find(buildId)
        if (build.projectId != projectId) missing("Сборка не найдена в проекте")
        requireEngineerBuild(build)

        val snapshot = snapshot(build)
        val result = build.resultId
        if (
            build.status != BuildStatus.READY ||
            build.decision != BuildReviewDecision.APPROVED ||
            build.revision != projectRevision ||
            snapshot.preview ||
            result == null
        ) {
            conflict("Нужна актуальная утверждённая сборка")
        }

        return ApprovedBuild(buildId, snapshot.sourceId, result, credits(build))
    }

    @Transactional
    fun request(project: UUID, subject: String, idempotencyKey: String?, body: BuildInput): BuildView {
        val context = access.mixer(project, subject, true)
        val key = idempotencyKey ?: UUID.randomUUID().toString()
        if (key.isBlank() || key.length > MAX_BUILD_REQUEST_KEY_LENGTH) invalid("Некорректный Idempotency-Key")
        if (body.retryId != null && body.sceneId != null) invalid("Выберите повтор сборки или сцену")

        val request = mapper.writeValueAsString(body)
        val existing = repository.findByProjectIdAndRequestKey(project, key)
        if (existing != null) {
            if (existing.requestBody != request) conflict("Idempotency-Key уже использован с другими параметрами")
            return view(existing, context)
        }

        val retry = body.retryId?.let(::find)
        if (retry != null && retry.projectId != project) missing("Сборка не найдена в проекте")

        val snapshot = retry?.let(::snapshot) ?: currentSnapshot(context, body.sceneId)
        val contributors = buildCredits(project, subject, retry)
        val build = repository.saveAndFlush(
            BuildEntity(
                project, key, request, mapper.writeValueAsString(snapshot), snapshot.revision, subject,
                mapper.writeValueAsString(contributors),
            ),
        )
        val id = checkNotNull(build.id)

        queue.enqueue(MediaCommand(UUID.randomUUID(), id, id, MediaCommandType.BUILD_REQUESTED, snapshot))
        signals.changed(project)

        return view(build, context)
    }

    private fun currentSnapshot(project: ProjectContext, sceneId: UUID?): BuildSnapshot {
        val source = project.sourceId ?: conflict("Загрузите исходное видео")
        if (sceneId == null) {
            val unready = takes.unready(project.id)
            if (unready.isNotEmpty()) {
                val lines = unready.take(MAX_UNREADY_LINES_IN_ERROR).joinToString { it.take(MAX_LINE_TEXT_IN_ERROR) }
                conflict("Нет выбранных дублей для реплик: $lines")
            }
        }
        return mixes.snapshot(project.id, source, project.revision, sceneId)
    }

    private fun buildCredits(project: UUID, engineer: String, retry: BuildEntity?): List<Credit> {
        val team = access.credits(project, engineer)
        if (retry == null) return team

        val original = credits(retry)
        val additions = team.filter { it.subject == engineer && it.kind == "ENGINEER" }
        return (original + additions).distinctBy { Triple(it.subject, it.kind, it.role) }
    }

    @Transactional
    fun cancel(id: UUID, subject: String) {
        val project = access.mixer(projectId(id), subject, true)
        val build = locked(id)
        if (build.status == BuildStatus.CANCELLED) return
        if (build.status.terminal) conflict("Сборка уже завершена")

        build.status = BuildStatus.CANCELLED

        queue.enqueue(MediaCommand(UUID.randomUUID(), id, id, MediaCommandType.CANCEL_BUILD))

        signals.changed(project.id)
    }

    @Transactional
    fun decide(id: UUID, subject: String, body: BuildDecision) {
        val project = access.editor(projectId(id), subject)
        val build = locked(id)
        if (build.status != BuildStatus.READY || snapshot(build).preview) conflict("Нужна завершённая полная сборка")
        if (body.approve) requireEngineerBuild(build)
        if (body.approve && build.revision != project.revision) conflict("Материалы изменились. Запустите новую сборку")
        if (!body.approve && body.note.isBlank()) invalid("Укажите замечание к сборке")
        if (body.approve && build.decision == BuildReviewDecision.RETURNED) {
            conflict("После возврата звукорежиссёр должен запустить новую сборку")
        }

        val decision = if (body.approve) BuildReviewDecision.APPROVED else BuildReviewDecision.RETURNED
        val note = body.note.trim()
        if (build.decision == decision && build.note == note) return
        build.decision = decision
        build.note = note
        build.decidedBy = subject
        build.decidedAt = OffsetDateTime.now(ZoneOffset.UTC)

        val message = if (body.approve) "Режиссёр утвердил сборку" else "Режиссёр вернул сборку с замечанием"
        access.productionRecipients(project.id).filterNot { it == subject }.forEach {
            notices.send(it, message, "?project=${project.id}&section=builds&build=$id")
        }
        signals.changed(project.id)
    }

    private fun requireEngineerBuild(build: BuildEntity) {
        if (build.engineerSubject == null) conflict("Попросите звукорежиссёра запустить сборку")
    }
}

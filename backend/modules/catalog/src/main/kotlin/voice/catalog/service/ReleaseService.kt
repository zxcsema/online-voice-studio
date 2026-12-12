package voice.catalog.service

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import voice.catalog.entity.ReleaseCommentEntity
import voice.catalog.entity.ReleaseEntity
import voice.catalog.repository.ReleaseCommentRepository
import voice.catalog.repository.ReleaseRepository
import voice.contracts.catalog.CommentInput
import voice.contracts.catalog.ReleaseComment
import voice.contracts.catalog.ReleaseDetail
import voice.contracts.catalog.ReleaseInput
import voice.contracts.catalog.ReleaseSummary
import voice.contracts.studio.Credit
import voice.contracts.web.conflict
import voice.contracts.web.invalid
import voice.contracts.web.missing
import voice.identity.api.ProfileDirectory
import voice.media.api.MediaAssets
import voice.production.api.ApprovedBuilds
import voice.studio.api.StudioProjects
import java.util.UUID

@Service
@Transactional(readOnly = true)
internal class ReleaseService(
    private val repository: ReleaseRepository,
    private val comments: ReleaseCommentRepository,
    private val access: StudioProjects,
    private val assets: MediaAssets,
    private val builds: ApprovedBuilds,
    private val mapper: ObjectMapper,
    private val profiles: ProfileDirectory,
) {
    data class Publication(val id: UUID, val created: Boolean)

    fun list(): List<ReleaseSummary> = repository.catalog().map(ReleaseEntity::summary)

    fun project(id: UUID, subject: String): List<ReleaseSummary> {
        access.owner(id, subject)
        val release = repository.findByProjectIdAndCanonicalReleaseIdIsNull(id) ?: return emptyList()
        return listOf(release.summary().copy(buildId = release.buildId))
    }

    fun portfolio(username: String): List<ReleaseSummary> {
        val profile = profiles.byUsername(username)
        val credit = mapper.writeValueAsString(listOf(mapOf("subject" to profile.subject, "kind" to "ACTOR")))
        return repository.portfolio(credit).map(ReleaseEntity::summary)
    }

    fun detail(id: UUID): ReleaseDetail {
        val canonicalId = visibleReleaseId(id)
        val release = repository.findByIdAndVisibleTrue(canonicalId) ?: missing("Выпуск не найден")
        if (!access.isActive(release.projectId)) missing("Выпуск не найден")
        val history = comments.findAllByReleaseIdOrderByCreatedAtAscIdAsc(canonicalId)
        val authors = profiles.bySubjects(history.map { it.subject })
        val versions = repository.related(release.sourceId, canonicalId)

        return ReleaseDetail(
            release.summary(),
            assets.link(release.assetId, release.projectId),
            mapper.readValue(release.credits, object : TypeReference<List<Credit>>() {}),
            history.map {
                val author = authors[it.subject]
                ReleaseComment(
                    checkNotNull(it.id),
                    author?.name ?: "Зритель",
                    author?.username,
                    it.body,
                    it.timeMs,
                    checkNotNull(it.createdAt),
                    it.parentId,
                    it.buildId != release.buildId,
                )
            },
            versions.map(ReleaseEntity::summary),
        )
    }

    @Transactional
    fun publish(id: UUID, subject: String, body: ReleaseInput): Publication {
        val project = publishingProject(id, subject)
        val existing = repository.findByProjectIdAndCanonicalReleaseIdIsNull(id)
        if (existing != null) {
            if (existing.buildId != body.buildId) conflict("Опубликованный выпуск нельзя изменить")
            return Publication(checkNotNull(existing.id), created = false)
        }

        val build = builds.approved(project.id, project.revision, body.buildId)
        val release = repository.save(
            ReleaseEntity(
                id,
                build.id,
                build.sourceId,
                build.resultId,
                body.title.trim(),
                body.description.trim(),
                mapper.writeValueAsString(build.credits),
            ),
        )
        access.publish(id)
        return Publication(checkNotNull(release.id), created = true)
    }

    @Transactional
    fun comment(id: UUID, subject: String, body: CommentInput): UUID {
        val canonicalId = visibleReleaseId(id)
        val release = repository.findVisibleForUpdate(canonicalId) ?: missing("Выпуск не найден")
        if (!access.isActive(release.projectId)) missing("Выпуск не найден")
        val parent = body.parentId
        if (parent != null && !comments.existsByIdAndReleaseId(parent, canonicalId)) missing("Комментарий не найден")

        val time = body.timeMs
        if (time != null && body.videoId != null && body.videoId != release.assetId) {
            conflict("Выпуск обновился. Обновите страницу перед добавлением таймкода")
        }
        if (time != null && time > assets.get(release.assetId).durationMs) invalid("Таймкод выходит за пределы ролика")

        val comment = comments.save(ReleaseCommentEntity(canonicalId, subject, body.body.trim(), time, parent, release.buildId))
        return checkNotNull(comment.id)
    }

    private fun publishingProject(id: UUID, subject: String) = access.owner(id, subject, true).also {
        if (it.contestId != null) conflict("Конкурсная работа доступна организатору через заявку")
    }

    private fun visibleReleaseId(id: UUID): UUID =
        repository.findVisibleCanonicalId(id) ?: missing("Выпуск не найден")
}

package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import voice.studio.api.SceneInterval
import voice.studio.entity.SceneEntity
import java.util.UUID

internal interface SceneRepository : JpaRepository<SceneEntity, UUID> {
    fun findByIdAndProjectId(id: UUID, projectId: UUID): SceneEntity?

    fun existsByProjectIdAndEndMsGreaterThan(projectId: UUID, duration: Long): Boolean

    @Query(
        """
        select count(s) > 0 from SceneEntity s where s.id = :scene and s.projectId = :project
        and s.startMs <= :start and s.endMs >= :end
        """,
    )
    fun containsInterval(project: UUID, scene: UUID, start: Long, end: Long): Boolean

    @Query(
        """
        select new voice.studio.api.SceneInterval(s.startMs, s.endMs)
        from SceneEntity s where s.projectId = :project and s.id = :scene
        """,
    )
    fun interval(project: UUID, scene: UUID): SceneInterval?
}

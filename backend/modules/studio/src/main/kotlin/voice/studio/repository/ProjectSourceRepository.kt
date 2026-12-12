package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.studio.entity.ProjectSourceEntity
import voice.studio.entity.ProjectSourceId
import java.util.UUID

internal interface ProjectSourceRepository : JpaRepository<ProjectSourceEntity, ProjectSourceId> {
    fun findAllByIdProjectIdOrderByIdVersionDesc(projectId: UUID): List<ProjectSourceEntity>

    fun findFirstByIdProjectIdOrderByIdVersionDesc(projectId: UUID): ProjectSourceEntity?

    fun existsByIdProjectIdAndAssetId(projectId: UUID, assetId: UUID): Boolean
}

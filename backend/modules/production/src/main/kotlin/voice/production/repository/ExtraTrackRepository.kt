package voice.production.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import voice.production.entity.ExtraTrackEntity
import java.util.UUID

internal interface ExtraTrackRepository : JpaRepository<ExtraTrackEntity, UUID> {
    fun findAllByProjectIdOrderByNameAscIdAsc(projectId: UUID): List<ExtraTrackEntity>

    @Modifying
    @Query("delete from ExtraTrackEntity t where t.projectId = :project and t.id = :id")
    fun remove(project: UUID, id: UUID): Int
}

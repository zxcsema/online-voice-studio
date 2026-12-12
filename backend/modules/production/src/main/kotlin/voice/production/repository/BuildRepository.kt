package voice.production.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import voice.production.entity.BuildEntity
import java.util.UUID

internal interface BuildRepository : JpaRepository<BuildEntity, UUID> {
    fun findAllByProjectIdOrderByCreatedAtDesc(projectId: UUID): List<BuildEntity>

    fun findByProjectIdAndRequestKey(projectId: UUID, requestKey: String): BuildEntity?

    @Query("select b.projectId from BuildEntity b where b.id = :id")
    fun findProjectId(id: UUID): UUID?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BuildEntity b where b.id = :id")
    fun findForUpdate(id: UUID): BuildEntity?
}

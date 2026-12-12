package voice.catalog.repository

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import voice.catalog.entity.ReleaseEntity
import java.util.UUID

internal interface ReleaseRepository : JpaRepository<ReleaseEntity, UUID> {
    @Query(
        value = """
        SELECT r.* FROM releases r JOIN projects p ON p.id = r.project_id
        WHERE r.visible AND r.canonical_release_id IS NULL AND p.archived_at IS NULL
        ORDER BY r.created_at DESC
        """,
        nativeQuery = true,
    )
    fun catalog(): List<ReleaseEntity>

    fun findByProjectIdAndCanonicalReleaseIdIsNull(projectId: UUID): ReleaseEntity?

    @Query(
        """
        SELECT r.* FROM releases r JOIN projects p ON p.id = r.project_id
        WHERE r.visible AND r.canonical_release_id IS NULL AND p.archived_at IS NULL
        AND r.source_id = :sourceId AND r.id <> :id ORDER BY r.created_at DESC
        """,
        nativeQuery = true,
    )
    fun related(sourceId: UUID, id: UUID): List<ReleaseEntity>

    fun findByIdAndVisibleTrue(id: UUID): ReleaseEntity?

    @Query("select coalesce(r.canonicalReleaseId, r.id) from ReleaseEntity r where r.id = :id and r.visible = true")
    fun findVisibleCanonicalId(id: UUID): UUID?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReleaseEntity r where r.id = :id and r.visible = true")
    fun findVisibleForUpdate(id: UUID): ReleaseEntity?

    @Query(
        value = """
        SELECT r.* FROM releases r JOIN projects p ON p.id = r.project_id
        WHERE r.visible AND r.canonical_release_id IS NULL AND p.archived_at IS NULL
        AND r.credits @> CAST(:credit AS jsonb) ORDER BY r.created_at DESC
        """,
        nativeQuery = true,
    )
    fun portfolio(credit: String): List<ReleaseEntity>
}

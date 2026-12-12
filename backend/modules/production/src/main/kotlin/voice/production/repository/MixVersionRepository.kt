package voice.production.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.production.entity.MixVersionEntity
import voice.production.entity.MixVersionId
import java.util.UUID

internal interface MixVersionRepository : JpaRepository<MixVersionEntity, MixVersionId> {
    fun findFirstByIdProjectIdOrderByIdVersionDesc(projectId: UUID): MixVersionEntity?
}

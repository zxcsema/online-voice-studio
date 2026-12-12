package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.studio.entity.CharacterEntity
import java.util.UUID

internal interface CharacterRepository : JpaRepository<CharacterEntity, UUID> {
    fun findByIdAndProjectId(id: UUID, projectId: UUID): CharacterEntity?

    fun existsByIdAndProjectId(id: UUID, projectId: UUID): Boolean
}

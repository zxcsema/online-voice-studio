package voice.contests.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.contests.entity.PremiereCommandEntity
import voice.contracts.contests.PremiereCommandStatus
import java.util.UUID

internal interface PremiereCommandRepository : JpaRepository<PremiereCommandEntity, UUID> {
    fun findByIdAndSubject(id: UUID, subject: String): PremiereCommandEntity?

    fun findAllByPremiereIdAndStatusOrderByCreatedAtAscIdAsc(
        premiereId: UUID,
        status: PremiereCommandStatus,
    ): List<PremiereCommandEntity>
}

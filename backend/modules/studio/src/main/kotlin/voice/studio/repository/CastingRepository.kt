package voice.studio.repository

import org.springframework.data.jpa.repository.JpaRepository
import voice.studio.entity.Casting
import java.util.UUID

interface CastingRepository : JpaRepository<Casting, UUID>

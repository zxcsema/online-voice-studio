package voice.media.api

import java.util.UUID

interface ProjectMediaAccess {
    fun isActive(id: UUID): Boolean
}

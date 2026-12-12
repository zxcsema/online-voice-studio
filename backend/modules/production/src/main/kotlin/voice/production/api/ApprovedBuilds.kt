package voice.production.api

import java.util.UUID

interface ApprovedBuilds {
    fun approved(projectId: UUID, projectRevision: Long, buildId: UUID): ApprovedBuild
}

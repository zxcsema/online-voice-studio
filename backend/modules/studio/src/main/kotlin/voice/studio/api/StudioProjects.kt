package voice.studio.api

import voice.contracts.studio.Credit
import voice.contracts.studio.ProjectRequest
import java.util.UUID

interface StudioProjects {
    fun project(id: UUID, lock: Boolean = false): ProjectContext
    fun owner(id: UUID, subject: String, lock: Boolean = false): ProjectContext
    fun editor(id: UUID, subject: String): ProjectContext
    fun view(id: UUID, subject: String, lock: Boolean = false): ProjectContext
    fun production(id: UUID, subject: String): ProjectContext
    fun mixer(id: UUID, subject: String, lock: Boolean = false): ProjectContext

    fun change(id: UUID)
    fun publish(id: UUID)
    fun isActive(id: UUID): Boolean
    fun recipients(project: ProjectContext): List<String>
    fun productionRecipients(id: UUID): List<String>
    fun credits(id: UUID, engineerSubject: String? = null): List<Credit>
    fun contestParticipants(contest: UUID): List<String>
    fun ownedContestProjects(contest: UUID, subject: String): List<UUID>
    fun createContestProject(
        subject: String,
        input: ProjectRequest,
        contestId: UUID,
        sourceId: UUID,
        organizer: String,
    ): UUID
}

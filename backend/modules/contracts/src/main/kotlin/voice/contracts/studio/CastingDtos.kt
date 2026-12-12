package voice.contracts.studio

import java.util.UUID

enum class ApplicationStatus {
    SUBMITTED,
    ACCEPTED,
    REJECTED,
}

data class CastingResponse(
    val role: String,
    val brief: String,
    val open: Boolean,
    val applications: List<ApplicationResponse>,
)

data class ApplicationResponse(val id: UUID, val candidate: String, val message: String, val status: ApplicationStatus)

data class MyApplicationResponse(
    val projectId: UUID,
    val projectTitle: String,
    val role: String,
    val message: String,
    val status: ApplicationStatus,
)

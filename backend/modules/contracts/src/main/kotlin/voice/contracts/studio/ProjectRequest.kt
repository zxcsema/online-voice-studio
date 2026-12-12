package voice.contracts.studio

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class ProjectRequest(
    @field:NotBlank
    @field:Size(max = 200)
    val title: String,

    val description: String = "",
)

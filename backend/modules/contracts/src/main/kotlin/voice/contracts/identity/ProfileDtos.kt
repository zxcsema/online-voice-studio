package voice.contracts.identity

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

const val MAX_PROFILE_NAME_LENGTH = 120
const val MAX_PROFILE_BIO_LENGTH = 2000

data class Profile(val subject: String, val username: String, val name: String, val bio: String)

data class PublicProfile(val username: String, val name: String, val bio: String)

data class ProfileInput(
    @field:NotBlank @field:Size(max = MAX_PROFILE_NAME_LENGTH) val name: String,
    @field:Size(max = MAX_PROFILE_BIO_LENGTH) val bio: String = "",
)

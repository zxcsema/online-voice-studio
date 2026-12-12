package voice.app.dto.auth

import com.fasterxml.jackson.databind.PropertyNamingStrategies
import com.fasterxml.jackson.databind.annotation.JsonNaming
import jakarta.validation.constraints.NotBlank

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
internal data class AuthConfigDto(
    val authorizationUrl: String,
    val logoutUrl: String,
    val clientId: String,
    val redirectUri: String,
    val postLogoutRedirectUri: String,
)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
internal data class AuthCodeRequestDto(@field:NotBlank val code: String, @field:NotBlank val redirectUri: String)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
internal data class RefreshRequestDto(@field:NotBlank val refreshToken: String)

@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy::class)
internal data class TokenResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val expiresIn: Long,
    val refreshExpiresIn: Long,
    val tokenType: String,
    val idToken: String?,
)

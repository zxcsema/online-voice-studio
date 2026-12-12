package voice.app.service

import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import org.springframework.web.server.ResponseStatusException
import voice.app.config.KeycloakProperties
import voice.app.dto.auth.AuthCodeRequestDto
import voice.app.dto.auth.AuthConfigDto
import voice.app.dto.auth.TokenResponseDto
import java.net.http.HttpClient
import java.time.Duration

@Service
internal class KeycloakService(private val keycloak: KeycloakProperties, builder: RestClient.Builder) {
    private val http = builder.requestFactory(
        JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build())
            .apply { setReadTimeout(Duration.ofSeconds(10)) },
    ).build()

    fun getConfig() = AuthConfigDto(
        keycloak.publicEndpoint("auth"),
        keycloak.publicEndpoint("logout"),
        keycloak.clientId,
        keycloak.redirectUri,
        keycloak.frontendRoot,
    )

    fun exchangeCodeForTokens(request: AuthCodeRequestDto): TokenResponseDto {
        if (request.redirectUri != keycloak.redirectUri) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Адрес возврата не разрешён")
        }

        return requestTokens(
            "authorization_code",
            mapOf("code" to request.code, "redirect_uri" to keycloak.redirectUri),
            HttpStatus.BAD_REQUEST,
        )
    }

    fun refreshAccessToken(refreshToken: String): TokenResponseDto = requestTokens(
        "refresh_token",
        mapOf("refresh_token" to refreshToken),
        HttpStatus.UNAUTHORIZED,
    )

    private fun requestTokens(
        grant: String,
        parameters: Map<String, String>,
        invalidGrantStatus: HttpStatus,
    ): TokenResponseDto {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", grant)
            add("client_id", keycloak.clientId)
            add("client_secret", keycloak.clientSecret)
            setAll(parameters)
        }
        try {
            return http.post().uri(keycloak.tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(TokenResponseDto::class.java)
                ?.takeIf { it.expiresIn > 0 && it.accessToken.isNotBlank() && it.refreshToken.isNotBlank() }
                ?: throw RestClientException("Invalid token response")
        } catch (failure: RestClientResponseException) {
            val error = runCatching { failure.getResponseBodyAs(KeycloakError::class.java)?.error }.getOrNull()
            if (error == "invalid_grant") {
                val message = if (invalidGrantStatus == HttpStatus.UNAUTHORIZED) {
                    "Сессия завершилась. Войдите снова."
                } else {
                    "Код входа недействителен или уже использован"
                }
                throw ResponseStatusException(invalidGrantStatus, message)
            }
            throw unavailable()
        } catch (_: RestClientException) {
            throw unavailable()
        }
    }

    private fun unavailable() =
        ResponseStatusException(HttpStatus.BAD_GATEWAY, "Не удалось получить токены от Keycloak")

    private data class KeycloakError(val error: String)
}

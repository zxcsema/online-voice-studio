package voice.app.web

import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import voice.app.dto.auth.AuthCodeRequestDto
import voice.app.dto.auth.RefreshRequestDto
import voice.app.service.KeycloakService

@RestController
@RequestMapping("/api/auth")
internal class AuthController(private val keycloak: KeycloakService) {
    @GetMapping("/config")
    fun config() = keycloak.getConfig()

    @PostMapping("/callback")
    fun callback(@Valid @RequestBody code: AuthCodeRequestDto) = keycloak.exchangeCodeForTokens(code)

    @PostMapping("/refresh")
    fun refresh(@Valid @RequestBody request: RefreshRequestDto) = keycloak.refreshAccessToken(request.refreshToken)
}

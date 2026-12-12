package voice.identity.controller

import jakarta.validation.Valid
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import voice.contracts.identity.Profile
import voice.contracts.identity.ProfileInput
import voice.contracts.identity.PublicProfile
import voice.identity.api.synchronize
import voice.identity.service.ProfileService

@RestController
@RequestMapping("/api")
internal class ProfileController(private val profiles: ProfileService) {
    @GetMapping("/me")
    fun me(@AuthenticationPrincipal user: Jwt): Profile = profiles.synchronize(user)

    @PutMapping("/me")
    fun change(@AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: ProfileInput): Profile =
        profiles.change(user, body)

    @GetMapping("/public/profiles/{username}")
    fun profile(@PathVariable username: String): PublicProfile = profiles.byUsername(username).let {
        PublicProfile(it.username, it.name, it.bio)
    }
}

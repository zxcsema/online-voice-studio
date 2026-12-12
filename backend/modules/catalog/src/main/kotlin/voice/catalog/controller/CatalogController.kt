package voice.catalog.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.catalog.service.ReleaseService
import voice.contracts.catalog.CommentInput
import voice.identity.api.ProfileDirectory
import voice.identity.api.synchronize
import java.util.UUID

@RestController
@RequestMapping("/api")
internal class CatalogController(private val releases: ReleaseService, private val profiles: ProfileDirectory) {
    @GetMapping("/public/releases")
    fun catalog() = releases.list()

    @GetMapping("/public/releases/{id}")
    fun release(@PathVariable id: UUID) = releases.detail(id)

    @GetMapping("/public/profiles/{username}/portfolio")
    fun portfolio(@PathVariable username: String) = releases.portfolio(username)

    @PostMapping("/releases/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    fun comment(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: CommentInput,
    ): UUID {
        profiles.synchronize(user)
        return releases.comment(id, user.subject, body)
    }
}

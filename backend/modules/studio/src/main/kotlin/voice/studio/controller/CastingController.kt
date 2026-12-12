package voice.studio.controller

import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import voice.studio.service.CastingQueries
import java.util.UUID

@RestController
@RequestMapping("/api")
class CastingController(private val history: CastingQueries) {
    @GetMapping("/castings/applications/mine")
    fun mine(@AuthenticationPrincipal user: Jwt) = history.listMine(user.subject)

    @GetMapping("/projects/{projectId}/casting")
    fun project(@PathVariable projectId: UUID, @AuthenticationPrincipal user: Jwt) =
        history.getForOwner(projectId, user.subject)
}

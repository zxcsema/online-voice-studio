package voice.studio.controller

import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import voice.studio.service.ProjectAccess
import voice.studio.service.ScriptQueries
import java.util.UUID

@RestController
@RequestMapping("/api/workspace")
internal class WorkspaceController(private val access: ProjectAccess, private val queries: ScriptQueries) {
    @GetMapping("/projects")
    fun projects(@AuthenticationPrincipal user: Jwt) = access.list(user.subject)

    @GetMapping("/projects/{id}")
    fun workspace(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = queries.workspace(id, user.subject)

    @GetMapping("/tasks")
    fun tasks(@AuthenticationPrincipal user: Jwt) = queries.tasks(user.subject)

    @GetMapping("/priorities")
    fun priorities(@AuthenticationPrincipal user: Jwt) = queries.priorities(user.subject)
}

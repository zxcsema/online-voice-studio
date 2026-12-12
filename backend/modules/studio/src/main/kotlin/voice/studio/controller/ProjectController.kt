package voice.studio.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.contracts.studio.ProjectRequest
import voice.contracts.studio.ProjectResponse
import voice.studio.service.ProjectService
import java.util.UUID

@RestController
@RequestMapping("/api/projects")
internal class ProjectController(private val service: ProjectService) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@AuthenticationPrincipal user: Jwt, @Valid @RequestBody request: ProjectRequest): ProjectResponse =
        service.create(user.subject, request)

    @GetMapping
    fun list(@AuthenticationPrincipal user: Jwt): List<ProjectResponse> = service.list(user.subject)

    @GetMapping("/{id}")
    fun get(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt): ProjectResponse = service.get(id, user.subject)

    @PutMapping("/{id}")
    fun update(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody request: ProjectRequest,
    ): ProjectResponse = service.update(id, user.subject, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun archiveLegacy(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = service.archive(id, user.subject)

    @PutMapping("/{id}/archive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun archive(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = service.archive(id, user.subject)

    @PutMapping("/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun restore(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = service.restore(id, user.subject)
}

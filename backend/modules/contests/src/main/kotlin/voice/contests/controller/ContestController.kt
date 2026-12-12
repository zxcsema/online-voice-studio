package voice.contests.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import voice.contests.service.ContestService
import voice.contracts.contests.ContestInput
import voice.contracts.studio.ProjectRequest
import java.util.UUID

@RestController
@RequestMapping("/api")
internal class ContestController(private val contests: ContestService) {
    @GetMapping("/public/contests")
    fun list() = contests.list()

    @GetMapping("/public/contests/{id}")
    fun publicDetail(@PathVariable id: UUID) = contests.detail(id, null)

    @GetMapping("/contests/mine")
    fun mine(@AuthenticationPrincipal user: Jwt) = contests.list(user.subject)

    @GetMapping("/contests/{id}")
    fun detail(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = contests.detail(id, user.subject)

    @PostMapping("/contests")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestPart data: ContestInput,
        @RequestPart file: MultipartFile,
    ) = contests.save(null, user.subject, data, file)

    @PutMapping("/contests/{id}")
    fun edit(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestPart data: ContestInput,
        @RequestPart(required = false) file: MultipartFile?,
    ) = contests.save(id, user.subject, data, file)

    @PutMapping("/contests/{id}/open")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun open(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = contests.open(id, user.subject)

    @PutMapping("/contests/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun close(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = contests.close(id, user.subject)

    @PostMapping("/contests/{id}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    fun createProject(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: ProjectRequest,
    ) = contests.createProject(id, user.subject, body)
}

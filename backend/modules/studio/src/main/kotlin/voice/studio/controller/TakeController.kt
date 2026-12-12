package voice.studio.controller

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
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import voice.contracts.studio.TakeReviewInput
import voice.identity.api.ProfileDirectory
import voice.identity.api.synchronize
import voice.studio.service.TakeService
import java.util.UUID

@RestController
@RequestMapping("/api/workspace/projects/{id}/lines/{line}/takes")
internal class TakeController(private val takes: TakeService, private val profiles: ProfileDirectory) {
    @GetMapping
    fun takes(@PathVariable id: UUID, @PathVariable line: UUID, @AuthenticationPrincipal user: Jwt) =
        takes.list(id, line, user.subject)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun uploadTake(
        @PathVariable id: UUID,
        @PathVariable line: UUID,
        @AuthenticationPrincipal user: Jwt,
        @RequestParam file: MultipartFile,
        @RequestParam(required = false) previous: UUID?,
    ): UUID {
        profiles.synchronize(user)
        return takes.upload(id, line, user.subject, file, previous)
    }

    @PutMapping("/{take}/submit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun submitTake(
        @PathVariable id: UUID,
        @PathVariable line: UUID,
        @PathVariable take: UUID,
        @AuthenticationPrincipal user: Jwt,
    ) = takes.submit(id, line, take, user.subject)

    @PutMapping("/{take}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reviewTake(
        @PathVariable id: UUID,
        @PathVariable line: UUID,
        @PathVariable take: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: TakeReviewInput,
    ) = takes.review(id, line, take, user.subject, body)

    @PutMapping("/{take}/select")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun selectTake(
        @PathVariable id: UUID,
        @PathVariable line: UUID,
        @PathVariable take: UUID,
        @AuthenticationPrincipal user: Jwt,
    ) = takes.select(id, line, take, user.subject)
}

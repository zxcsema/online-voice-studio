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
import voice.contracts.studio.AuditionInput
import voice.identity.api.ProfileDirectory
import voice.identity.api.synchronize
import voice.studio.service.AuditionService
import java.util.UUID

@RestController
@RequestMapping("/api/workspace")
internal class AuditionController(private val service: AuditionService, private val profiles: ProfileDirectory) {
    @GetMapping("/auditions")
    fun auditions(@AuthenticationPrincipal user: Jwt) = service.openAuditions(user.subject)

    @GetMapping("/auditions/mine")
    fun myAuditions(@AuthenticationPrincipal user: Jwt) = service.mine(user.subject)

    @PostMapping("/auditions/{id}/takes")
    @ResponseStatus(HttpStatus.CREATED)
    fun submitAudition(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @RequestParam file: MultipartFile,
        @RequestParam(defaultValue = "") message: String,
    ): UUID {
        profiles.synchronize(user)
        return service.submit(id, user.subject, file, message)
    }

    @GetMapping("/auditions/{id}/takes")
    fun candidates(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = service.candidates(id, user.subject)

    @GetMapping("/projects/{id}/auditions")
    fun projectAuditions(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) =
        service.projectAuditions(id, user.subject)

    @PostMapping("/projects/{id}/characters/{character}/auditions")
    @ResponseStatus(HttpStatus.CREATED)
    fun open(
        @PathVariable id: UUID,
        @PathVariable character: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: AuditionInput,
    ) = service.open(id, character, user.subject, body)

    @PutMapping("/projects/{id}/auditions/{audition}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun close(@PathVariable id: UUID, @PathVariable audition: UUID, @AuthenticationPrincipal user: Jwt) =
        service.close(id, audition, user.subject)
}

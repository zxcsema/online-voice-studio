package voice.production.controller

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
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import voice.contracts.production.MixInput
import voice.production.service.MixService
import java.util.UUID

@RestController
@RequestMapping("/api/projects/{id}/mix")
internal class MixController(private val mixes: MixService) {
    @GetMapping
    fun mix(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = mixes.view(id, user.subject)

    @PutMapping
    fun save(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: MixInput) =
        mixes.save(id, user.subject, body)

    @PostMapping("/tracks")
    @ResponseStatus(HttpStatus.CREATED)
    fun track(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @RequestParam name: String,
        @RequestParam file: MultipartFile,
    ) = mixes.add(id, user.subject, name, file)

    @DeleteMapping("/tracks/{track}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun remove(@PathVariable id: UUID, @PathVariable track: UUID, @AuthenticationPrincipal user: Jwt) =
        mixes.remove(id, user.subject, track)
}

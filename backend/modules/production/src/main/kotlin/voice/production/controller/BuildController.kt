package voice.production.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import voice.contracts.production.BuildDecision
import voice.contracts.production.BuildInput
import voice.production.events.BuildSignals
import voice.production.service.BuildService
import voice.studio.api.StudioProjects
import java.util.UUID

@RestController
@RequestMapping("/api")
internal class BuildController(
    private val builds: BuildService,
    private val access: StudioProjects,
    private val signals: BuildSignals,
) {
    @PostMapping("/projects/{id}/builds")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun request(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @RequestBody body: BuildInput,
        @RequestHeader("Idempotency-Key", required = false) key: String?,
    ) = builds.request(id, user.subject, key, body)

    @GetMapping("/projects/{id}/builds")
    fun list(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = builds.list(id, user.subject)

    @GetMapping("/projects/{id}/builds/events", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun events(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt): SseEmitter {
        access.production(id, user.subject)
        return signals.subscribe(id)
    }

    @GetMapping("/builds/{id}")
    fun build(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = builds.get(id, user.subject)

    @PutMapping("/builds/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = builds.cancel(id, user.subject)

    @PutMapping("/builds/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decide(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: BuildDecision) =
        builds.decide(id, user.subject, body)
}

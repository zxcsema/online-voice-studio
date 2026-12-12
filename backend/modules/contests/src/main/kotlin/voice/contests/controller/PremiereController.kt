package voice.contests.controller

import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.contests.events.PremiereEvents
import voice.contests.service.PremiereCommands
import voice.contests.service.PremiereQueries
import voice.contests.service.PremiereResults
import voice.contracts.contests.PremiereCommandInput
import java.util.UUID

@RestController
@RequestMapping("/api")
internal class PremiereController(
    private val premieres: PremiereQueries,
    private val commands: PremiereCommands,
    private val results: PremiereResults,
    private val events: PremiereEvents,
) {
    @GetMapping("/public/premieres/{id}/state")
    fun state(@PathVariable id: UUID) = premieres.state(id)

    @GetMapping("/public/premieres/{id}/events", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun events(@PathVariable id: UUID) = premieres.visible(id).let { events.subscribe(id) }

    @GetMapping("/public/premieres/{id}/results")
    fun results(@PathVariable id: UUID) = results.results(id)

    @PostMapping("/premieres/{id}/commands")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun command(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @RequestBody body: PremiereCommandInput,
    ) = commands.submit(id, user.subject, body.action)

    @GetMapping("/commands/{id}")
    fun commandStatus(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = commands.find(id, user.subject)
}

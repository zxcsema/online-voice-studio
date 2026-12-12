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
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.contests.service.ContestEntryService
import voice.contracts.contests.EntryDecision
import voice.contracts.contests.EntryInput
import java.util.UUID

@RestController
@RequestMapping("/api/contests/{id}/entries")
internal class ContestEntryController(private val entries: ContestEntryService) {
    @GetMapping
    fun entries(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) = entries.list(id, user.subject)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun submit(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: EntryInput) =
        entries.submit(id, user.subject, body)

    @PutMapping("/versions/{version}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decide(
        @PathVariable id: UUID,
        @PathVariable version: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: EntryDecision,
    ) = entries.decide(id, version, user.subject, body)

    @PutMapping("/{entry}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(@PathVariable id: UUID, @PathVariable entry: UUID, @AuthenticationPrincipal user: Jwt) =
        entries.withdraw(id, entry, user.subject)
}

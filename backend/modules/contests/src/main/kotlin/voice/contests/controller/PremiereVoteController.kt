package voice.contests.controller

import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.validation.Errors
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import voice.contests.service.PremiereVoting
import voice.contracts.contests.VoteInput
import voice.contracts.web.invalid
import java.util.UUID

@RestController
@RequestMapping("/api/windows/{id}/vote")
internal class PremiereVoteController(private val voting: PremiereVoting) {
    @GetMapping
    fun mine(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt): ResponseEntity<VoteInput> =
        voting.mine(id, user.subject)?.let { ResponseEntity.ok(it) } ?: ResponseEntity.noContent().build()

    @PutMapping
    fun vote(
        @PathVariable id: UUID,
        @AuthenticationPrincipal user: Jwt,
        @Valid @RequestBody body: VoteInput,
        errors: Errors,
    ): VoteInput {
        if (errors.hasErrors()) invalid("Введите три целых балла от 1 до 5")
        return voting.vote(id, user.subject, body)
    }
}

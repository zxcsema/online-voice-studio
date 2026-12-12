package voice.contests.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.contests.service.ContestProgramService
import voice.contests.service.ContestService
import voice.contracts.contests.PremiereDate
import voice.contracts.contests.ProgramInput
import java.util.UUID

@RestController
@RequestMapping("/api/contests/{id}")
internal class ContestProgramController(
    private val contests: ContestService,
    private val programs: ContestProgramService,
) {
    @PutMapping("/premiere-date")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun reschedule(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @RequestBody body: PremiereDate) =
        contests.reschedule(id, user.subject, body.premiereAt)

    @PutMapping("/program")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun program(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @Valid @RequestBody body: ProgramInput) =
        programs.save(id, user.subject, body)
}

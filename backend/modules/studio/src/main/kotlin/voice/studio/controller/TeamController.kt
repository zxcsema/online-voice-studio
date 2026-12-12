package voice.studio.controller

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
import voice.contracts.studio.InvitationAnswer
import voice.contracts.studio.InvitationInput
import voice.studio.service.TeamService
import java.util.UUID

@RestController
@RequestMapping("/api/workspace")
internal class TeamController(private val team: TeamService) {
    @GetMapping("/invitations")
    fun invitations(@AuthenticationPrincipal user: Jwt) = team.invitations(user.subject)

    @GetMapping("/projects/{id}/invitations")
    fun projectInvitations(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt) =
        team.projectInvitations(id, user.subject)

    @PostMapping("/projects/{id}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    fun invite(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @RequestBody body: InvitationInput) =
        team.invite(id, user.subject, body)

    @PutMapping("/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun answer(@PathVariable id: UUID, @AuthenticationPrincipal user: Jwt, @RequestBody body: InvitationAnswer) =
        team.answer(id, user.subject, body.accept)

    @DeleteMapping("/projects/{id}/invitations/{invitation}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancel(@PathVariable id: UUID, @PathVariable invitation: UUID, @AuthenticationPrincipal user: Jwt) =
        team.cancel(id, invitation, user.subject)

    @DeleteMapping("/projects/{id}/assignments/{assignment}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun end(@PathVariable id: UUID, @PathVariable assignment: UUID, @AuthenticationPrincipal user: Jwt) =
        team.end(id, assignment, user.subject)
}

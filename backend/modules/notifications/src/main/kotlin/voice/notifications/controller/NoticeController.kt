package voice.notifications.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import voice.contracts.notifications.Notice
import voice.notifications.service.NoticeService
import java.util.UUID

@RestController
@RequestMapping("/api/notifications")
internal class NoticeController(private val notices: NoticeService) {
    @GetMapping
    fun list(@AuthenticationPrincipal user: Jwt, @RequestParam(defaultValue = "0") page: Int) =
        notices.list(user.subject, page)

    @GetMapping("/unread")
    fun unread(@AuthenticationPrincipal user: Jwt): List<Notice> = notices.unread(user.subject)

    @PutMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun read(@AuthenticationPrincipal user: Jwt, @PathVariable id: UUID) = notices.read(user.subject, id)
}

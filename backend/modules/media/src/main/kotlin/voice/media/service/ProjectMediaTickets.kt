package voice.media.service

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val TICKET_TTL = Duration.ofMinutes(10)
private const val TICKET_ALGORITHM = "HmacSHA256"

@Component
internal class ProjectMediaTickets(@Value("\${studio.media.ticket-secret:}") secret: String) {
    private val key = if (secret.isBlank()) KeyGenerator.getInstance(TICKET_ALGORITHM).generateKey()
        else SecretKeySpec(secret.toByteArray(), TICKET_ALGORITHM)

    fun url(project: UUID, asset: UUID): String {
        val expires = Instant.now().plus(TICKET_TTL).epochSecond
        return "/api/public/project-media/$project/$asset?expires=$expires&ticket=${sign(project, asset, expires)}"
    }

    fun valid(project: UUID, asset: UUID, expires: Long, ticket: String): Boolean =
        expires > Instant.now().epochSecond &&
            MessageDigest.isEqual(sign(project, asset, expires).toByteArray(), ticket.toByteArray())

    private fun sign(project: UUID, asset: UUID, expires: Long): String {
        val mac = Mac.getInstance(TICKET_ALGORITHM).apply { init(key) }
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(mac.doFinal("project-media:$project:$asset:$expires".toByteArray()))
    }
}

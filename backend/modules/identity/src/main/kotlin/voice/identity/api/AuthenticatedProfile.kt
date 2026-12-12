package voice.identity.api

import org.springframework.security.oauth2.jwt.Jwt
import voice.contracts.identity.Profile

fun ProfileDirectory.synchronize(user: Jwt): Profile {
    val subject = checkNotNull(user.subject)
    val username = user.getClaimAsString("preferred_username") ?: subject
    val name = user.getClaimAsString("name")?.takeIf(String::isNotBlank) ?: username
    return synchronize(subject, username, name)
}

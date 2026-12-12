package voice.app.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("studio.oauth2")
internal class KeycloakProperties(
    val frontendOrigin: String,
    val issuerUri: String,
    val internalIssuerUri: String,
    val clientSecret: String,
) {
    val clientId = "studio-demo-backend"
    val frontendRoot: String get() = frontendOrigin.trimEnd('/') + "/"
    val redirectUri: String get() = frontendRoot + "callback"
    val tokenUri: String get() = "$internalIssuerUri/protocol/openid-connect/token"

    fun publicEndpoint(name: String) = "$issuerUri/protocol/openid-connect/$name"
}

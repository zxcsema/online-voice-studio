package voice.app.config

import jakarta.servlet.DispatcherType
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher

@Configuration
@EnableConfigurationProperties(KeycloakProperties::class)
internal class SecurityConfig {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        val paths = PathPatternRequestMatcher.withDefaults()
        http.requestCache { it.disable() }
        http.logout { it.disable() }
        http.headers { headers -> headers.referrerPolicy { it.policy(ReferrerPolicy.NO_REFERRER) } }
        http {
            csrf { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                authorize(DispatcherTypeRequestMatcher(DispatcherType.ERROR), permitAll)
                authorize(DispatcherTypeRequestMatcher(DispatcherType.ASYNC), permitAll)
                authorize("/actuator/health", permitAll)
                authorize(paths.matcher(HttpMethod.GET, "/api/auth/config"), permitAll)
                authorize(paths.matcher(HttpMethod.POST, "/api/auth/callback"), permitAll)
                authorize(paths.matcher(HttpMethod.POST, "/api/auth/refresh"), permitAll)
                authorize(paths.matcher(HttpMethod.GET, "/api/public/**"), permitAll)
                authorize(paths.matcher(HttpMethod.HEAD, "/api/public/project-media/**"), permitAll)
                authorize(anyRequest, authenticated)
            }
            oauth2ResourceServer { jwt { } }
        }
        return http.build()
    }
}

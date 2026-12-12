package voice.app.web

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Configuration
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.servlet.HandlerInterceptor
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class CommandAudit : WebMvcConfigurer {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val methods = setOf("POST", "PUT", "PATCH", "DELETE")

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(object : HandlerInterceptor {
            override fun afterCompletion(
                request: HttpServletRequest,
                response: HttpServletResponse,
                handler: Any,
                ex: Exception?,
            ) {
                if (request.method !in methods || response.status !in 200..299) return
                val subject = SecurityContextHolder.getContext().authentication?.name ?: return
                logger.info(
                    "Studio command subject={} method={} resource={} status={}",
                    subject,
                    request.method,
                    request.requestURI,
                    response.status,
                )
            }
        }).addPathPatterns("/api/**")
    }
}

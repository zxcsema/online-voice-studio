package voice.contracts.web

enum class ApiFailureStatus(val code: Int) {
    FORBIDDEN(403),
    NOT_FOUND(404),
    CONFLICT(409),
    UNPROCESSABLE_ENTITY(422),
}

class ApiFailure(val status: ApiFailureStatus, val detail: String) : RuntimeException(detail)

fun missing(message: String): Nothing = throw ApiFailure(ApiFailureStatus.NOT_FOUND, message)
fun forbidden(message: String): Nothing = throw ApiFailure(ApiFailureStatus.FORBIDDEN, message)
fun conflict(message: String): Nothing = throw ApiFailure(ApiFailureStatus.CONFLICT, message)
fun invalid(message: String): Nothing = throw ApiFailure(ApiFailureStatus.UNPROCESSABLE_ENTITY, message)

package voice.app.web

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.multipart.MaxUploadSizeExceededException
import voice.contracts.web.ApiFailure

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(ApiFailure::class)
    fun failure(error: ApiFailure): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(error.status.code), error.detail)

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun conflict() =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Данные уже существуют или используются в других записях")

    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun fileSize() = ProblemDetail.forStatusAndDetail(HttpStatus.PAYLOAD_TOO_LARGE, "Файл превышает допустимый размер")
}

package com.example.realtimeapp.exception

import com.example.realtimeapp.exception.handler.DataAccessExceptionHandler
import com.example.realtimeapp.exception.handler.JwtExceptionHandler
import com.example.realtimeapp.model.dto.ErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.NoHandlerFoundException
import java.time.LocalDateTime
import java.util.*
import io.jsonwebtoken.JwtException as JwtLibException

/**
 * Global Exception Handler for all REST API endpoints.
 * Delegates to specialized handlers for specific exception types.
 * Provides consistent error response format across the application.
 */
@RestControllerAdvice
class GlobalExceptionHandler(
    private val jwtExceptionHandler: JwtExceptionHandler,
    private val dataAccessExceptionHandler: DataAccessExceptionHandler
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    // ==================== Application Exceptions ====================

    @ExceptionHandler(ApplicationException::class)
    fun handleApplicationException(
        ex: ApplicationException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        val logLevel = when (ex.httpStatus) {
            HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN, HttpStatus.BAD_REQUEST -> "warn"
            HttpStatus.NOT_FOUND -> "debug"
            else -> "error"
        }
        logException(correlationId, ex, logLevel)

        val response = createErrorResponse(
            correlationId = correlationId,
            status = ex.httpStatus,
            errorCode = ex.errorCode,
            message = ex.message ?: "An application error occurred",
            path = request.getDescription(false).removePrefix("uri="),
            details = ex.details.takeIf { it.isNotEmpty() }
        )
        return ResponseEntity(response, ex.httpStatus)
    }

    // ==================== JWT & Authentication Errors ====================

    @ExceptionHandler(JwtLibException::class)
    fun handleJwtException(
        ex: JwtLibException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        return jwtExceptionHandler.handleJwtException(ex, request)
    }

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDeniedException(
        ex: AccessDeniedException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.warn("[$correlationId] Access denied: ${ex.message}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.FORBIDDEN,
            errorCode = "FORBIDDEN_ACCESS",
            message = "Access denied: ${ex.message ?: "You do not have permission to access this resource"}",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.FORBIDDEN)
    }

    // ==================== Validation & Input Errors ====================

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        val fieldErrors = ex.bindingResult.allErrors.associate { error ->
            val fieldName = (error as? FieldError)?.field ?: error.objectName
            fieldName to (error.defaultMessage ?: "Validation failed")
        }

        logger.warn("[$correlationId] Validation failed: $fieldErrors")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.BAD_REQUEST,
            errorCode = "VALIDATION_FAILED",
            message = "Request validation failed",
            path = request.getDescription(false).removePrefix("uri="),
            details = fieldErrors
        )
        return ResponseEntity(response, HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleHttpMessageNotReadable(
        ex: HttpMessageNotReadableException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.warn("[$correlationId] Malformed request payload: ${ex.message}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.BAD_REQUEST,
            errorCode = "MALFORMED_PAYLOAD",
            message = "Request body is malformed or invalid JSON",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleMethodArgumentTypeMismatch(
        ex: MethodArgumentTypeMismatchException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.warn("[$correlationId] Type mismatch for parameter ${ex.name}: expected ${ex.requiredType?.simpleName ?: "unknown"}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.BAD_REQUEST,
            errorCode = "INVALID_PARAMETER",
            message = "Invalid parameter '${ex.name}': expected ${ex.requiredType?.simpleName ?: "unknown"} type",
            path = request.getDescription(false).removePrefix("uri="),
            details = mapOf("parameter" to ex.name)
        )
        return ResponseEntity(response, HttpStatus.BAD_REQUEST)
    }

    // ==================== Resource Errors ====================

    @ExceptionHandler(NoHandlerFoundException::class)
    fun handleNoHandlerFound(
        ex: NoHandlerFoundException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.debug("[$correlationId] Endpoint not found: ${ex.httpMethod} ${ex.requestURL}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.NOT_FOUND,
            errorCode = "ENDPOINT_NOT_FOUND",
            message = "Endpoint ${ex.httpMethod} ${ex.requestURL} not found",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.NOT_FOUND)
    }

    // ==================== Database Errors ====================

    @ExceptionHandler(DataAccessException::class)
    fun handleDataAccessException(
        ex: DataAccessException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        return dataAccessExceptionHandler.handleDataAccessException(ex, request)
    }

    // ==================== Standard Java Exceptions ====================

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleIllegalArgument(
        ex: IllegalArgumentException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.warn("[$correlationId] Illegal argument: ${ex.message}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.BAD_REQUEST,
            errorCode = "INVALID_ARGUMENT",
            message = ex.message ?: "Invalid argument provided",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.BAD_REQUEST)
    }

    @ExceptionHandler(IllegalStateException::class)
    fun handleIllegalState(
        ex: IllegalStateException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.warn("[$correlationId] Illegal state: ${ex.message}")

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.CONFLICT,
            errorCode = "ILLEGAL_STATE",
            message = ex.message ?: "Operation cannot be performed in current state",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.CONFLICT)
    }

    @ExceptionHandler(NullPointerException::class)
    fun handleNullPointer(
        ex: NullPointerException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.error("[$correlationId] Null pointer exception: ${ex.message}", ex)

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.INTERNAL_SERVER_ERROR,
            errorCode = "NULL_POINTER",
            message = "An unexpected error occurred during processing",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.INTERNAL_SERVER_ERROR)
    }

    // ==================== Generic Exception ====================

    @ExceptionHandler(Exception::class)
    fun handleGenericException(
        ex: Exception,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.error("[$correlationId] Unhandled exception: ${ex.message}", ex)

        val response = createErrorResponse(
            correlationId = correlationId,
            status = HttpStatus.INTERNAL_SERVER_ERROR,
            errorCode = "INTERNAL_ERROR",
            message = "An unexpected error occurred",
            path = request.getDescription(false).removePrefix("uri=")
        )
        return ResponseEntity(response, HttpStatus.INTERNAL_SERVER_ERROR)
    }

    // ==================== Helper Methods ====================

    private fun createErrorResponse(
        correlationId: String,
        status: HttpStatus,
        errorCode: String,
        message: String,
        path: String,
        details: Any? = null
    ): ErrorResponse {
        return ErrorResponse(
            timestamp = LocalDateTime.now(),
            status = status.value(),
            error = status.reasonPhrase,
            errorCode = errorCode,
            message = message,
            path = path,
            correlationId = correlationId,
            details = details
        )
    }

    private fun logException(correlationId: String, ex: Exception, level: String) {
        val logMessage = "[$correlationId] ${ex.javaClass.simpleName}: ${ex.message}"
        when (level) {
            "debug" -> logger.debug(logMessage)
            "warn" -> logger.warn(logMessage)
            else -> logger.error(logMessage, ex)
        }
    }
}




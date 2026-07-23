package com.example.realtimeapp.exception.handler

import com.example.realtimeapp.model.dto.ErrorResponse
import io.jsonwebtoken.ExpiredJwtException
import io.jsonwebtoken.MalformedJwtException
import io.jsonwebtoken.UnsupportedJwtException
import io.jsonwebtoken.security.SignatureException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.context.request.WebRequest
import java.time.LocalDateTime
import java.util.*
import io.jsonwebtoken.JwtException as JwtLibException

/**
 * Handles JWT and authentication-related exceptions.
 */
@Service
class JwtExceptionHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    enum class JwtErrorType {
        EXPIRED, INVALID_SIGNATURE, MALFORMED, UNSUPPORTED, UNKNOWN
    }

    fun handleJwtException(
        ex: JwtLibException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        val jwtErrorType = when (ex) {
            is ExpiredJwtException -> JwtErrorType.EXPIRED
            is SignatureException -> JwtErrorType.INVALID_SIGNATURE
            is MalformedJwtException -> JwtErrorType.MALFORMED
            is UnsupportedJwtException -> JwtErrorType.UNSUPPORTED
            else -> JwtErrorType.UNKNOWN
        }

        logger.warn("[$correlationId] JWT validation failed: type=$jwtErrorType, message=${ex.message}")

        val response = ErrorResponse(
            timestamp = LocalDateTime.now(),
            status = HttpStatus.UNAUTHORIZED.value(),
            error = HttpStatus.UNAUTHORIZED.reasonPhrase,
            errorCode = "JWT_VALIDATION_FAILED",
            message = "JWT authentication failed: ${ex.message ?: "Invalid token"}",
            path = request.getDescription(false).removePrefix("uri="),
            correlationId = correlationId,
            details = mapOf("jwtErrorType" to jwtErrorType.name)
        )
        return ResponseEntity(response, HttpStatus.UNAUTHORIZED)
    }
}


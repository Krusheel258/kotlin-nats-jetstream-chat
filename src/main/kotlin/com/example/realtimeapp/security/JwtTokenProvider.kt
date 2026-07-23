package com.example.realtimeapp.security

import com.example.realtimeapp.config.JwtConfig
import com.example.realtimeapp.exception.JwtErrorType
import io.jsonwebtoken.*
import io.jsonwebtoken.security.Keys
import io.jsonwebtoken.security.SignatureException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.nio.charset.StandardCharsets
import java.util.*
import com.example.realtimeapp.exception.JwtException as AppJwtException

@Component
class JwtTokenProvider(
    private val jwtCfg: JwtConfig
) {
    private val logger = LoggerFactory.getLogger(JwtTokenProvider::class.java)

    // HS256 signing key (supports Base64 or plain secrets)
    private val signingKey = run {
        val s = jwtCfg.secret.trim()
        try {
            val decoded = Base64.getDecoder().decode(s)
            Keys.hmacShaKeyFor(decoded)
        } catch (_: IllegalArgumentException) {
            Keys.hmacShaKeyFor(s.toByteArray(StandardCharsets.UTF_8))
        }
    }

    companion object {
        private const val USER_ID = "userId"
        private const val USERNAME = "username"
    }

    /**
     * Parses and validates JWT token
     * @throws JwtException if token is invalid, expired, or malformed
     */
    private fun parse(token: String): Jws<Claims> {
        return try {
            Jwts.parser().verifyWith(signingKey).build().parseSignedClaims(token)
        } catch (ex: ExpiredJwtException) {
            logger.warn("JWT token expired: {}", ex.message)
            throw AppJwtException(
                "JWT token has expired",
                ex,
                JwtErrorType.EXPIRED
            )
        } catch (ex: SignatureException) {
            logger.warn("Invalid JWT signature: {}", ex.message)
            throw AppJwtException(
                "Invalid JWT signature",
                ex,
                JwtErrorType.INVALID_SIGNATURE
            )
        } catch (ex: MalformedJwtException) {
            logger.warn("Malformed JWT token: {}", ex.message)
            throw AppJwtException(
                "JWT token is malformed",
                ex,
                JwtErrorType.MALFORMED
            )
        } catch (ex: UnsupportedJwtException) {
            logger.warn("Unsupported JWT token: {}", ex.message)
            throw AppJwtException(
                "JWT token format is not supported",
                ex,
                JwtErrorType.UNSUPPORTED
            )
        } catch (ex: IllegalArgumentException) {
            logger.warn("JWT claims string is empty: {}", ex.message)
            throw AppJwtException(
                "JWT claims string is empty or invalid",
                ex,
                JwtErrorType.MALFORMED
            )
        } catch (ex: io.jsonwebtoken.JwtException) {
            logger.warn("JWT processing failed: {}", ex.message)
            throw AppJwtException(
                "JWT processing failed: ${ex.message}",
                ex,
                JwtErrorType.UNKNOWN
            )
        }
    }

    /**
     * Validates JWT token
     * @throws JwtException if token is invalid
     */
    fun validateToken(token: String) {
        if (token.isBlank()) {
            throw AppJwtException(
                "JWT token cannot be empty",
                null,
                JwtErrorType.MALFORMED
            )
        }
        // Will throw JwtException if invalid
        parse(token)
    }

    /**
     * Extracts user ID from token
     * @throws JwtException if token is invalid or claims are missing
     */
    fun extractUserId(token: String): String {
        return try {
            val claims = parse(token).payload
            claims[USER_ID]?.toString()
                ?: claims.subject
                ?: throw AppJwtException(
                    "userId claim not found in token",
                    null,
                    JwtErrorType.MISSING_CLAIMS
                )
        } catch (ex: AppJwtException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to extract userId from token: {}", ex.message, ex)
            throw AppJwtException(
                "Failed to extract userId from token: ${ex.message}",
                ex,
                JwtErrorType.UNKNOWN
            )
        }
    }

    /**
     * Extracts username from token
     * @throws JwtException if token is invalid or claims are missing
     */
    fun extractUsername(token: String): String {
        return try {
            val claims = parse(token).payload
            claims[USERNAME]?.toString()
                ?: claims.subject
                ?: throw AppJwtException(
                    "username claim not found in token",
                    null,
                    JwtErrorType.MISSING_CLAIMS
                )
        } catch (ex: AppJwtException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to extract username from token: {}", ex.message, ex)
            throw AppJwtException(
                "Failed to extract username from token: ${ex.message}",
                ex,
                JwtErrorType.UNKNOWN
            )
        }
    }

    /**
     * Extracts token from query string (for WebSocket connections)
     * @return token string or null if not found
     */
    fun extractTokenFromQuery(query: String?): String? {
        if (query.isNullOrEmpty()) return null
        return query.split("&")
            .map { it.split("=") }
            .firstOrNull { it.size == 2 && it[0] == "token" }
            ?.get(1)
    }
}
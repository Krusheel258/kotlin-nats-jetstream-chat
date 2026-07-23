package com.example.realtimeapp.ws.interceptor

import com.example.realtimeapp.security.JwtTokenProvider
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Validates JWT tokens during WebSocket handshake.
 */
@Service
class JwtTokenValidator(
    private val jwtTokenProvider: JwtTokenProvider
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun validateAndExtractToken(query: String?): String? {
        if (query == null) {
            logger.warn("No query parameters provided")
            return null
        }

        val token = jwtTokenProvider.extractTokenFromQuery(query)
        if (token == null) {
            logger.warn("No token found in query parameters")
            return null
        }

        return try {
            jwtTokenProvider.validateToken(token)
            token
        } catch (ex: Exception) {
            logger.warn("Token validation failed: ${ex.message}")
            null
        }
    }
}


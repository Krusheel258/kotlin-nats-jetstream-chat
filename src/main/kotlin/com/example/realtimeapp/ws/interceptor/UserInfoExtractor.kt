package com.example.realtimeapp.ws.interceptor

import com.example.realtimeapp.security.JwtTokenProvider
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Extracts and validates user information from JWT tokens.
 */
@Service
class UserInfoExtractor {
    private val logger = LoggerFactory.getLogger(javaClass)

    data class UserInfo(val userId: Long, val username: String)

    fun extractUserInfo(jwtTokenProvider: JwtTokenProvider, token: String): UserInfo? {
        return try {
            val userId = try {
                jwtTokenProvider.extractUserId(token)
            } catch (ex: Exception) {
                logger.warn("Failed to extract userId from token: ${ex.message}")
                return null
            }

            val username = try {
                jwtTokenProvider.extractUsername(token)
            } catch (ex: Exception) {
                logger.warn("Failed to extract username from token: ${ex.message}")
                return null
            }

            if (userId.isBlank() || username.isBlank()) {
                logger.warn("UserId or username is blank after extraction")
                return null
            }

            val userIdLong = try {
                userId.toLong()
            } catch (ex: NumberFormatException) {
                logger.warn("Failed to convert userId to Long: $userId", ex)
                return null
            }

            if (userIdLong <= 0) {
                logger.warn("Extracted userId is not positive: $userIdLong")
                return null
            }

            UserInfo(userIdLong, username)
        } catch (ex: Exception) {
            logger.error("Error extracting user info from token", ex)
            null
        }
    }
}


package com.example.realtimeapp.security

import com.example.realtimeapp.config.JwtConfig
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.nio.charset.StandardCharsets
import java.util.*

/**
 * Mock Token Controller for testing and development
 *
 * Provides JWT token generation for testing without actual authentication
 * Endpoint: GET /auth/mock-token
 */
@RestController
@RequestMapping("/auth")
class MockTokenController(
    private val jwtCfg: JwtConfig
) {
    private val logger = LoggerFactory.getLogger(MockTokenController::class.java)

    /**
     * Generates a mock JWT token for testing
     *
     * @param userId User ID claim (default: "1")
     * @param username Username claim (default: "demo-user")
     * @param ttlSeconds Token time-to-live in seconds (default: 36000000 = ~416 days)
     * @return Map containing "token" key with JWT string
     */
    @GetMapping("/mock-token")
    fun mockToken(
        @RequestParam("userId", required = false, defaultValue = "1") userId: String,
        @RequestParam("username", required = false, defaultValue = "demo-user") username: String,
        @RequestParam("ttlSeconds", required = false, defaultValue = "36000000") ttlSeconds: Long
    ): Map<String, String> {
        try {
            val now = System.currentTimeMillis()
            val exp = Date(now + ttlSeconds * 1000)  // Convert seconds to milliseconds

            val key = try {
                val decoded = Base64.getDecoder().decode(jwtCfg.secret.trim())
                Keys.hmacShaKeyFor(decoded)
            } catch (_: IllegalArgumentException) {
                Keys.hmacShaKeyFor(jwtCfg.secret.trim().toByteArray(StandardCharsets.UTF_8))
            }

            val token = Jwts.builder()
                .claim("userId", userId)
                .claim("username", username)
                .subject(username)
                .issuedAt(Date(now))
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact()

            logger.info("Generated mock token for userId=$userId, username=$username, expires=$exp")
            return mapOf("token" to token)
        } catch (ex: Exception) {
            logger.error("Failed to generate mock token", ex)
            throw IllegalStateException("Failed to generate JWT token: ${ex.message}", ex)
        }
    }
}

package com.example.realtimeapp.security

import com.example.realtimeapp.exception.JwtException
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter

/**
 * JWT Authentication Filter
 *
 * Runs before @RestControllerAdvice, so exceptions are NOT caught by GlobalExceptionHandler.
 * This is intentional - failed JWT validation should not break the filter chain.
 * Instead, failed authentication is handled by Spring Security's authorization checks.
 */
@Component
class JwtAuthenticationFilter(
    private val jwtTokenProvider: JwtTokenProvider
) : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(JwtAuthenticationFilter::class.java)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain
    ) {
        try {
            val token = extractToken(request)
            if (token != null) {
                authenticateUser(request, token)
            }
        } catch (ex: JwtException) {
            log.debug("JWT authentication skipped: ${ex.errorCode} - ${ex.message}")
        } catch (ex: Exception) {
            log.warn("Unexpected error in JWT authentication filter", ex)
        }

        // Always continue filter chain - authorization is handled by Spring Security
        filterChain.doFilter(request, response)
    }

    /**
     * Attempts to authenticate user from JWT token
     * @param request HTTP request
     * @param token JWT token string
     * @throws JwtException if token is invalid (caught and logged, not propagated)
     */
    private fun authenticateUser(request: HttpServletRequest, token: String) {
        try {
            // Validate token - throws JwtException if invalid
            jwtTokenProvider.validateToken(token)

            // Extract claims - throws JwtException if invalid
            val userId = jwtTokenProvider.extractUserId(token)
            val username = jwtTokenProvider.extractUsername(token)

            // Create authentication token
            val auth = UsernamePasswordAuthenticationToken(username, null, emptyList())
            auth.details = WebAuthenticationDetailsSource().buildDetails(request)
            SecurityContextHolder.getContext().authentication = auth

            log.debug("JWT authentication successful for user: $username (userId: $userId)")
        } catch (ex: JwtException) {
            log.debug("JWT validation failed for request: ${ex.errorCode}")
            // Re-throw to be caught by outer try-catch
            throw ex
        }
    }

    /**
     * Extracts Bearer token from Authorization header
     * @param request HTTP request
     * @return token string or null if not found
     */
    private fun extractToken(request: HttpServletRequest): String? {
        val header = request.getHeader("Authorization")
        return when {
            header == null -> {
                log.trace("No Authorization header found")
                null
            }

            header.startsWith("Bearer ") -> {
                val token = header.substring(7)
                token.ifBlank {
                    log.debug("Authorization header has empty token")
                    null
                }
            }

            else -> {
                log.trace("Authorization header does not start with 'Bearer '")
                null
            }
        }
    }
}

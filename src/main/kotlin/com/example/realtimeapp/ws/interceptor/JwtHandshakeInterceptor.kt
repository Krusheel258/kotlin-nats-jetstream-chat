package com.example.realtimeapp.ws.interceptor

import com.example.realtimeapp.security.JwtTokenProvider
import org.slf4j.LoggerFactory
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.stereotype.Component
import org.springframework.web.socket.server.HandshakeInterceptor
import org.springframework.web.socket.WebSocketHandler as WsHandler

/**
 * Handles JWT authentication during WebSocket handshake.
 * Validates token and extracts user information into session attributes.
 */
@Component
class JwtHandshakeInterceptor(
    private val jwtTokenProvider: JwtTokenProvider,
    private val jwtTokenValidator: JwtTokenValidator,
    private val userInfoExtractor: UserInfoExtractor
) : HandshakeInterceptor {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WsHandler,
        attributes: MutableMap<String, Any>
    ): Boolean {
        return try {
            val query = request.uri.query
            logger.info("WebSocket handshake attempt from ${request.remoteAddress} - Query: ${query?.take(50) ?: "none"}")

            // Validate token
            val token = jwtTokenValidator.validateAndExtractToken(query) ?: return false

            // Extract user info
            val userInfo = userInfoExtractor.extractUserInfo(jwtTokenProvider, token) ?: return false

            // Store in session attributes
            attributes["userId"] = userInfo.userId
            attributes["username"] = userInfo.username
            attributes["token"] = token

            logger.info("WebSocket authenticated - userId=${userInfo.userId}, username=${userInfo.username}")
            true
        } catch (ex: Exception) {
            logger.error("WebSocket handshake error", ex)
            false
        }
    }

    override fun afterHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WsHandler,
        exception: Exception?
    ) {
        if (exception != null) {
            logger.error("WebSocket handshake failed after connection", exception)
        } else {
            logger.info("WebSocket connection established")
        }
    }
}


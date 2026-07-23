package com.example.realtimeapp.config

import com.example.realtimeapp.ws.WebSocketHandler
import com.example.realtimeapp.ws.interceptor.JwtHandshakeInterceptor
import org.slf4j.LoggerFactory
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry
import org.springframework.web.socket.server.support.HttpSessionHandshakeInterceptor

/**
 * Configures WebSocket handler registration and interceptors.
 */
@EnableWebSocket
@Configuration
@EnableConfigurationProperties(WebSocketProperties::class)
class WebSocketConfig(
    private val wsHandler: WebSocketHandler,
    private val jwtHandshakeInterceptor: JwtHandshakeInterceptor,
    private val props: WebSocketProperties
) : WebSocketConfigurer {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        logger.info("Registering WebSocket handler at /ws with allowed origins: ${props.allowedOrigins}")
        registry.addHandler(wsHandler, "/ws")
            .setAllowedOrigins(*parseOrigins(props.allowedOrigins))
            .addInterceptors(
                HttpSessionHandshakeInterceptor(),
                jwtHandshakeInterceptor
            )
        logger.info("WebSocket handler registered successfully")
    }

    private fun parseOrigins(origins: String): Array<String> {
        return if (origins == "*") {
            arrayOf("*")
        } else {
            origins.split(",").map { it.trim() }.toTypedArray()
        }
    }
}

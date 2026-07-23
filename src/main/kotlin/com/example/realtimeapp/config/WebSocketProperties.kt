package com.example.realtimeapp.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.websocket")
data class WebSocketProperties(
    val allowedOrigins: String = "http://localhost:3000",
    val maxMessageSize: Long = 65536,
    val sessionTimeoutMs: Long = 120000,
    val heartbeatIntervalMs: Long = 30000
)

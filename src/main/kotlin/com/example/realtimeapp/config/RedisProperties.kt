package com.example.realtimeapp.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.redis")
data class RedisProperties(
    val host: String = "localhost",
    val port: Int = 6379,
    val password: String? = null,
    val username: String? = null,
    val timeout: Long = 3000,
    val prefix: String = "realtime",
    val sessionTTLSeconds: Long = 120,
    val subscriptionTTLSeconds: Long = 120,
    val heartbeatTTLSeconds: Long = 60
)
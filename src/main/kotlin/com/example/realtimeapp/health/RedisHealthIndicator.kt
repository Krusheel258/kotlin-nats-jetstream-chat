package com.example.realtimeapp.health

import org.springframework.boot.health.contributor.Health
import org.springframework.boot.health.contributor.HealthIndicator
import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.stereotype.Component


/**
 * Redis health indicator
 */
@Component("redis")
class RedisHealthIndicator(private val redisConnectionFactory: RedisConnectionFactory?) : HealthIndicator {
    override fun health(): Health {
        return try {
            if (redisConnectionFactory != null) {
                val connection = redisConnectionFactory.connection
                if (!connection.isClosed) {
                    connection.ping()
                    Health.up()
                        .withDetail("status", "PONG")
                        .withDetail("message", "Redis connection is healthy")
                        .build()
                } else {
                    Health.down()
                        .withDetail("message", "Unable to create Redis connection")
                        .build()
                }
            } else {
                Health.down()
                    .withDetail("message", "Redis connection factory is not available")
                    .build()
            }
        } catch (ex: Exception) {
            Health.down()
                .withDetail("message", ex.message ?: "Exception occurred while checking Redis health")
                .withException(ex)
                .build()
        }
    }
}
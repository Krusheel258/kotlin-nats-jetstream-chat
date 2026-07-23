package com.example.realtimeapp.service

import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service

@Service
class RedisEventPublisher(
    private val redis: StringRedisTemplate
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun publish(channel: String, message: String) {
        try {
            redis.convertAndSend(channel, message)
            logger.debug("Redis PubSub → published to channel=$channel")
        } catch (ex: Exception) {
            logger.error("Failed to publish to Redis channel=$channel", ex)
        }
    }
}

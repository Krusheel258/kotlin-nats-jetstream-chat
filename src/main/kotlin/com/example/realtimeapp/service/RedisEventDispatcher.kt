package com.example.realtimeapp.service

import com.example.realtimeapp.exception.CacheErrorType
import com.example.realtimeapp.exception.CacheException
import com.example.realtimeapp.exception.InitializationException
import jakarta.annotation.PostConstruct
import org.slf4j.LoggerFactory
import org.springframework.data.redis.connection.Message
import org.springframework.data.redis.connection.MessageListener
import org.springframework.data.redis.listener.PatternTopic
import org.springframework.data.redis.listener.RedisMessageListenerContainer
import org.springframework.stereotype.Service

@Service
class RedisEventDispatcher(
    private val container: RedisMessageListenerContainer,
    private val wsDeliveryService: WsDeliveryService
) : MessageListener {

    private val logger = LoggerFactory.getLogger(javaClass)

    override fun onMessage(message: Message, pattern: ByteArray?) {
        try {
            // Uncomment and implement if you want to handle Redis pub/sub events
            // val channel = message.channel.toString(Charsets.UTF_8)
            // val payload = message.body.toString(Charsets.UTF_8)
            // wsDeliveryService.deliverRedisMessageBroadcast(channel, payload)
            logger.trace("Redis message received on pattern ${pattern?.let { String(it) }}")
        } catch (ex: Exception) {
            logger.error("Redis PubSub dispatch error", ex)
            throw CacheException(
                "Failed to process Redis message: ${ex.message}",
                ex,
                CacheErrorType.READ_FAILED
            )
        }
    }

    @PostConstruct
    fun subscribe() {
        try {
            container.addMessageListener(this, PatternTopic("event.*"))
            logger.info("Redis PubSub → subscribed to event.* channels")
        } catch (ex: Exception) {
            logger.error("Failed to subscribe to Redis PubSub", ex)
            throw InitializationException("Failed to initialize Redis PubSub listener", ex)
        }
    }
}

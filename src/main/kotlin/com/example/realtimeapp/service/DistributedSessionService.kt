package com.example.realtimeapp.service

import com.example.realtimeapp.config.RedisProperties
import com.example.realtimeapp.exception.InvalidParameterException
import com.example.realtimeapp.exception.SessionStorageException
import com.example.realtimeapp.exception.SubscriptionException
import com.example.realtimeapp.exception.UnsubscriptionException
import com.example.realtimeapp.model.dto.SessionMetadata
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.RedisTemplate
import org.springframework.stereotype.Service
import java.util.concurrent.TimeUnit

@Service
class DistributedSessionService(
    private val redisTemplate: RedisTemplate<String, String>,
    private val objectMapper: ObjectMapper,
    private val redisProperties: RedisProperties
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    private fun sessionKey(userId: Long) = "${redisProperties.prefix}:session:$userId"
    private fun subscriptionsKey(userId: Long) = "${redisProperties.prefix}:subscriptions:$userId"
    private fun heartbeatKey(userId: Long) = "${redisProperties.prefix}:heartbeat:$userId"

    /**
     * Stores session metadata in Redis
     * @throws SessionStorageException if storage fails
     */
    fun storeSession(metadata: SessionMetadata) {
        try {
            if (metadata.userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            val key = sessionKey(metadata.userId)
            val json = objectMapper.writeValueAsString(metadata)
            redisTemplate.opsForValue().set(key, json, redisProperties.sessionTTLSeconds, TimeUnit.SECONDS)
            logger.debug("Session stored for userId=${metadata.userId}")
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to store session for userId=${metadata.userId}", ex)
            throw SessionStorageException(
                "Failed to store session in Redis: ${ex.message}",
                metadata.userId,
                ex
            )
        }
    }

    /**
     * Retrieves session metadata from Redis
     * @throws SessionStorageException if retrieval fails
     */
    fun getSession(userId: Long): SessionMetadata? {
        return try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            val json = redisTemplate.opsForValue().get(sessionKey(userId)) ?: return null
            objectMapper.readValue(json, SessionMetadata::class.java)
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to get session for userId=$userId", ex)
            throw SessionStorageException(
                "Failed to retrieve session from Redis: ${ex.message}",
                userId,
                ex
            )
        }
    }

    /**
     * Removes session and related data from Redis
     * @throws SessionStorageException if removal fails
     */
    fun removeSession(userId: Long) {
        try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            redisTemplate.delete(sessionKey(userId))
            redisTemplate.delete(subscriptionsKey(userId))
            redisTemplate.delete(heartbeatKey(userId))
            logger.debug("Session removed for userId=$userId")
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to remove session for userId=$userId", ex)
            throw SessionStorageException(
                "Failed to remove session from Redis: ${ex.message}",
                userId,
                ex
            )
        }
    }

    /**
     * Adds a subscription for the user
     * @throws SessionStorageException if operation fails
     */
    fun addSubscription(userId: Long, topic: String) {
        try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }
            if (topic.isBlank()) {
                throw SubscriptionException("Topic cannot be blank", topic)
            }

            redisTemplate.opsForSet().add(subscriptionsKey(userId), topic)
            redisTemplate.expire(subscriptionsKey(userId), redisProperties.subscriptionTTLSeconds, TimeUnit.SECONDS)
            logger.debug("Subscription added for userId=$userId, topic=$topic")
        } catch (ex: SubscriptionException) {
            throw ex
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to add subscription for userId=$userId, topic=$topic", ex)
            throw SubscriptionException("Failed to add subscription", topic, ex)
        }
    }

    /**
     * Removes a subscription for the user
     * @throws SessionStorageException if operation fails
     */
    fun removeSubscription(userId: Long, topic: String) {
        try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }
            if (topic.isBlank()) {
                throw UnsubscriptionException("Topic cannot be blank", topic)
            }

            redisTemplate.opsForSet().remove(subscriptionsKey(userId), topic)
            logger.debug("Subscription removed for userId=$userId, topic=$topic")
        } catch (ex: UnsubscriptionException) {
            throw ex
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to remove subscription for userId=$userId, topic=$topic", ex)
            throw UnsubscriptionException("Failed to remove subscription", topic, ex)
        }
    }

    /**
     * Gets all subscriptions for a user
     * @throws SessionStorageException if retrieval fails
     */
    fun getSubscriptions(userId: Long): Set<String> {
        return try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            redisTemplate.opsForSet().members(subscriptionsKey(userId))?.map { it.toString() }?.toSet() ?: emptySet()
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to get subscriptions for userId=$userId", ex)
            throw SessionStorageException(
                "Failed to retrieve subscriptions from Redis: ${ex.message}",
                userId,
                ex
            )
        }
    }

    /**
     * Records a heartbeat for the user
     * @throws SessionStorageException if operation fails
     */
    fun heartbeat(userId: Long) {
        try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            redisTemplate.opsForValue().set(
                heartbeatKey(userId),
                System.currentTimeMillis().toString(),
                redisProperties.heartbeatTTLSeconds,
                TimeUnit.SECONDS
            )
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.warn("Failed to record heartbeat for userId=$userId", ex)
            // Don't throw for heartbeat failures as they're non-critical
        }
    }

    /**
     * Gets the last heartbeat timestamp for a user
     * @throws SessionStorageException if retrieval fails
     */
    fun lastHeartbeat(userId: Long): Long? {
        return try {
            if (userId <= 0) {
                throw InvalidParameterException("userId must be positive", "userId")
            }

            redisTemplate.opsForValue().get(heartbeatKey(userId))?.toLongOrNull()
        } catch (ex: InvalidParameterException) {
            throw ex
        } catch (ex: Exception) {
            logger.error("Failed to get last heartbeat for userId=$userId", ex)
            throw SessionStorageException(
                "Failed to retrieve heartbeat from Redis: ${ex.message}",
                userId,
                ex
            )
        }
    }
}

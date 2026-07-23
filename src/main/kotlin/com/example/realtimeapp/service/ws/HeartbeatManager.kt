package com.example.realtimeapp.service.ws

import com.example.realtimeapp.config.WebSocketProperties
import com.example.realtimeapp.exception.InvalidParameterException
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages heartbeat tracking and stale session cleanup.
 */
@Service
class HeartbeatManager(
    private val webSocketProperties: WebSocketProperties,
    private val sessionManager: SessionManager,
    private val topicSubscriptionManager: TopicSubscriptionManager
) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val heartbeats = ConcurrentHashMap<Long, Long>()

    fun recordHeartbeat(userId: Long) {
        try {
            heartbeats[userId] = System.currentTimeMillis()
        } catch (ex: Exception) {
            logger.warn("Error recording heartbeat for userId=$userId", ex)
        }
    }

    fun initializeHeartbeat(userId: Long) {
        recordHeartbeat(userId)
    }

    @Scheduled(fixedRate = 15_000)
    fun cleanupStaleSessions() {
        try {
            val now = System.currentTimeMillis()
            val timeout = webSocketProperties.sessionTimeoutMs
            val staleSessions = mutableListOf<Long>()

            for ((userId, lastBeat) in heartbeats) {
                if (now - lastBeat > timeout) {
                    staleSessions.add(userId)
                }
            }
            staleSessions.forEach { userId ->
                try {
                    removeSession(userId)
                    logger.info("Removed stale session for userId=$userId")
                } catch (ex: Exception) {
                    logger.error("Error removing stale session for userId=$userId", ex)
                }
            }
        } catch (ex: Exception) {
            logger.error("Error cleaning up stale sessions", ex)
        }
    }

    private fun removeSession(userId: Long) {
        topicSubscriptionManager.removeAllSubscriptionsForUser(userId)
        sessionManager.removeSession(userId)
        heartbeats.remove(userId)
        logger.info("Session and subscriptions cleaned up for userId=$userId")
    }

    fun getHeartbeatsCount(): Int = heartbeats.size
}

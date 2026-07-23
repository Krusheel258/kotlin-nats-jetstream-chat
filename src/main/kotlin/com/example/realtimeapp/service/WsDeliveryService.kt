package com.example.realtimeapp.service

import com.example.realtimeapp.exception.WebSocketConnectionException
import com.example.realtimeapp.service.ws.HeartbeatManager
import com.example.realtimeapp.service.ws.MessageDeliveryService
import com.example.realtimeapp.service.ws.SessionManager
import com.example.realtimeapp.service.ws.TopicSubscriptionManager
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import org.springframework.web.socket.WebSocketSession

/**
 * Facade service that orchestrates WebSocket delivery operations.
 * Delegates to specialized managers for session, subscription, message delivery, and heartbeat management.
 */
@Service
class WsDeliveryService(
    private val sessionManager: SessionManager,
    private val topicSubscriptionManager: TopicSubscriptionManager,
    private val messageDeliveryService: MessageDeliveryService,
    private val heartbeatManager: HeartbeatManager
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun registerSession(userId: Long, session: WebSocketSession) {
        try {
            sessionManager.registerSession(userId, session)
            heartbeatManager.initializeHeartbeat(userId)
            logger.info("Session registered and heartbeat initialized for userId=$userId")
        } catch (ex: Exception) {
            logger.error("Failed to register WebSocket session for userId=$userId", ex)
            throw WebSocketConnectionException("Failed to register WebSocket session", ex)
        }
    }

    fun removeSession(userId: Long) {
        try {
            topicSubscriptionManager.removeAllSubscriptionsForUser(userId)
            sessionManager.removeSession(userId)
            logger.info("Session and subscriptions removed for userId=$userId")
        } catch (ex: Exception) {
            logger.error("Error removing WebSocket session for userId=$userId", ex)
        }
    }

    fun subscribe(userId: Long, topic: String) {
        topicSubscriptionManager.subscribe(userId, topic)
    }

    fun unsubscribe(userId: Long, topic: String) {
        topicSubscriptionManager.unsubscribe(userId, topic)
    }

    fun deliverJSMessageBroadCast(subject: String, data: ByteArray) {
        messageDeliveryService.deliverJSMessageBroadCast(subject, data)
    }

    fun updateHeartbeat(userId: Long) {
        heartbeatManager.recordHeartbeat(userId)
    }

    @Scheduled(fixedRateString = "${'$'}{app.websocket.heartbeat-interval-ms}")
    fun sendPing() {
        val count = messageDeliveryService.broadcastPing()
        logger.debug("Sent ping to $count sessions")
    }

}

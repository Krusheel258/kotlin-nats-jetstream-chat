package com.example.realtimeapp.service.ws

import com.example.realtimeapp.exception.InvalidParameterException
import com.example.realtimeapp.exception.MessageDeliveryException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles message delivery to subscribed users.
 */
@Service
class MessageDeliveryService(
    private val sessionManager: SessionManager,
    private val topicSubscriptionManager: TopicSubscriptionManager,
    private val heartbeatManager: HeartbeatManager
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun deliverJSMessageBroadCast(subject: String, data: ByteArray) {
        try {
            if (subject.isBlank()) throw InvalidParameterException("Subject cannot be blank", "subject")

            val users = topicSubscriptionManager.getSubscribersForTopic(subject)
            if (users.isEmpty()) {
                logger.debug("No subscribers for subject=$subject")
                return
            }

            val msg = TextMessage(String(data, Charsets.UTF_8))
            var count = 0
            var failedCount = 0

            for (userId in users) {
                val session = sessionManager.getSession(userId)
                logger.debug("Attempting delivery: userId=$userId, sessionId=${session?.id}, isOpen=${session?.isOpen}")

                if (session != null && session.isOpen) {
                    heartbeatManager.recordHeartbeat(userId)
                    if (safeSend(session, msg, userId)) {
                        count++
                    } else {
                        failedCount++
                    }
                } else {
                    logger.warn("Session not open or missing for userId=$userId, subject=$subject")
                    failedCount++
                }
            }

            if (count > 0) logger.debug("Delivered $count messages → $subject (failed: $failedCount)")
            if (failedCount > 0) logger.warn("Failed to deliver $failedCount messages to subject=$subject")
        } catch (ex: Exception) {
            logger.error("Error delivering message to subject=$subject", ex)
            throw MessageDeliveryException("Failed to deliver message to subject=$subject", subject, ex)
        }
    }

    private fun safeSend(session: WebSocketSession, message: TextMessage, userId: Long): Boolean {
        return try {
            synchronized(session) {
                if (session.isOpen) {
                    session.sendMessage(message)
                    true
                } else {
                    false
                }
            }
        } catch (ex: Exception) {
            logger.warn("Send failed → userId=$userId, sessionId=${session.id}: ${ex.message}")
            false
        }
    }

    fun broadcastPing(): Int {
        try {
            var count = 0
            for ((userId, session) in sessionManager.getAllSessions()) {
                if (session.isOpen) {
                    if (safeSend(session, TextMessage("""{"action":"PING"}"""), userId)) {
                        count++
                    }
                }
            }
            return count
        } catch (ex: Exception) {
            logger.error("Error sending ping to all sessions", ex)
            return 0
        }
    }
}


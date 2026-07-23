package com.example.realtimeapp.service.ws

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.WebSocketSession
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages WebSocket session registration, removal, and retrieval.
 */
@Service
class SessionManager {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val sessions = ConcurrentHashMap<Long, WebSocketSession>()

    fun registerSession(userId: Long, session: WebSocketSession) {
        try {
            sessions[userId]?.let { oldSession ->
                if (oldSession.isOpen) {
                    try { oldSession.close(CloseStatus.GOING_AWAY) } catch (_: Exception) {}
                }
            }
            sessions[userId] = session
            logger.info("WS session registered → userId=$userId, sessionId=${session.id}")
        } catch (ex: Exception) {
            logger.error("Failed to register WebSocket session for userId=$userId", ex)
            throw ex
        }
    }

    fun removeSession(userId: Long) {
        try {
            sessions[userId]?.let { session ->
                if (session.isOpen) {
                    try {
                        session.close(CloseStatus.GOING_AWAY)
                        logger.debug("WebSocket session closed for userId=$userId, sessionId=${session.id}")
                    } catch (closeEx: Exception) {
                        logger.warn("Error closing WebSocket session for userId=$userId: ${closeEx.message}")
                    }
                }
            }
            sessions.remove(userId)
            logger.info("WS session removed → userId=$userId")
        } catch (ex: Exception) {
            logger.error("Error removing WebSocket session for userId=$userId", ex)
        }
    }

    fun getSession(userId: Long): WebSocketSession? = sessions[userId]

    fun hasSession(userId: Long): Boolean = sessions.containsKey(userId)

    fun getAllSessions(): Map<Long, WebSocketSession> = sessions.toMap()

    fun getSessionsCount(): Int = sessions.size
}

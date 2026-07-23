package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.exception.WebSocketConnectionException
import com.example.realtimeapp.service.WsDeliveryService
import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles WebSocket session lifecycle events (connection, disconnection).
 */
@Service
class SessionHandler(
    private val wsDeliveryService: WsDeliveryService,
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun onConnectionEstablished(session: WebSocketSession) {
        try {
            val userId = session.attributes["userId"] as Long
            wsDeliveryService.registerSession(userId, session)
            val response = WsResponseFactory.connected(userId, session.id)
            session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))
            logger.info("WebSocket session established for userId=$userId, sessionId=${session.id}")
        } catch (ex: WebSocketConnectionException) {
            logger.error("WebSocket connection failed", ex)
            closeSession(session, CloseStatus.SERVER_ERROR)
        } catch (ex: Exception) {
            logger.error("Unexpected error establishing WebSocket connection", ex)
            closeSession(session, CloseStatus.SERVER_ERROR)
        }
    }

    fun onConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        try {
            val userId = session.attributes["userId"] as Long
            wsDeliveryService.removeSession(userId)
            logger.info("WebSocket session closed for userId=$userId, status=${status.code}")
        } catch (ex: Exception) {
            logger.error("Error closing WebSocket connection for sessionId=${session.id}", ex)
        }
    }

    fun onTransportError(session: WebSocketSession, exception: Throwable) {
        logger.error("WebSocket transport error for session ${session.id}: ${exception.message}", exception)
        closeSession(session, CloseStatus.SERVER_ERROR)
    }

    private fun closeSession(session: WebSocketSession, status: CloseStatus) {
        try {
            session.close(status)
        } catch (ex: Exception) {
            logger.error("Error closing session ${session.id}", ex)
        }
    }
}


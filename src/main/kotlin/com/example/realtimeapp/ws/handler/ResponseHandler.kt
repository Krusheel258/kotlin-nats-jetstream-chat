package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles response and error communication with WebSocket clients.
 */
@Service
class ResponseHandler(
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun sendErrorResponse(session: WebSocketSession, message: String) {
        try {
            if (session.isOpen) {
                val response = WsResponseFactory.error("WS_ERROR", message)
                session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))
            }
        } catch (ex: Exception) {
            logger.error("Failed to send error response for sessionId=${session.id}", ex)
        }
    }
}


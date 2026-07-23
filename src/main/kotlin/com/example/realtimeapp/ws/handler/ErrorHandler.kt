package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.exception.MessagePublishingException
import com.example.realtimeapp.exception.SubscriptionException
import com.example.realtimeapp.exception.UnsubscriptionException
import com.example.realtimeapp.exception.WebSocketException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.WebSocketSession

/**
 * Handles errors and exceptions from WebSocket command processing.
 */
@Service
class ErrorHandler(
    private val responseHandler: ResponseHandler
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun handleError(session: WebSocketSession, ex: Exception) {
        when (ex) {
            is SubscriptionException -> {
                logger.warn("Subscription error for sessionId=${session.id}: ${ex.message}")
                responseHandler.sendErrorResponse(session, "Subscription failed: ${ex.message}")
            }
            is UnsubscriptionException -> {
                logger.warn("Unsubscription error for sessionId=${session.id}: ${ex.message}")
                responseHandler.sendErrorResponse(session, "Unsubscription failed: ${ex.message}")
            }
            is MessagePublishingException -> {
                logger.warn("Publishing error for sessionId=${session.id}: ${ex.message}")
                responseHandler.sendErrorResponse(session, "Publishing failed: ${ex.message}")
            }
            is WebSocketException -> {
                logger.error("WebSocket error for sessionId=${session.id}: ${ex.message}")
                responseHandler.sendErrorResponse(session, "WebSocket error: ${ex.message}")
            }
            else -> {
                logger.error("Unexpected error handling WebSocket message for sessionId=${session.id}", ex)
                responseHandler.sendErrorResponse(session, "An unexpected error occurred")
            }
        }
    }
}


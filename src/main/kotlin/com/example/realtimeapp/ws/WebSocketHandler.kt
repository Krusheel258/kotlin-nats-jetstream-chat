package com.example.realtimeapp.ws

import com.example.realtimeapp.ws.handler.*
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.TextWebSocketHandler

/**
 * Main WebSocket handler that coordinates message handling and routing.
 * Delegates specific behaviors to specialized handler classes.
 */
@Component
class WebSocketHandler(
    private val sessionHandler: SessionHandler,
    private val commandParser: CommandParser,
    private val commandDispatcher: CommandDispatcher,
    private val errorHandler: ErrorHandler,
    private val responseHandler: ResponseHandler
) : TextWebSocketHandler() {

    private val logger = LoggerFactory.getLogger(javaClass)

    override fun afterConnectionEstablished(session: WebSocketSession) {
        sessionHandler.onConnectionEstablished(session)
    }

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        sessionHandler.onConnectionClosed(session, status)
    }

    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) {
        try {
            val userId = session.attributes["userId"] as Long
            val payload = message.payload

            val command = commandParser.parseCommand(payload)
            if (command == null) {
                responseHandler.sendErrorResponse(session, "Invalid command format")
                return
            }
            try {

                commandDispatcher.dispatch(userId, session, command)
            } catch (ex: Exception) {
                errorHandler.handleError(session, ex)
            }
        } catch (ex: Exception) {
            logger.error("Unexpected error in handleTextMessage for sessionId=${session.id}", ex)
            responseHandler.sendErrorResponse(session, "An unexpected error occurred")
        }
    }

    override fun handleTransportError(session: WebSocketSession, exception: Throwable) {
        sessionHandler.onTransportError(session, exception)
    }
}


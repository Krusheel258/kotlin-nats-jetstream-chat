package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.model.dto.PingCommand
import com.example.realtimeapp.model.dto.WsCommand
import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles PING commands.
 */
@Service
class PingHandler(
    private val objectMapper: ObjectMapper
) : CommandHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun handle(userId: Long, session: WebSocketSession, command: WsCommand) {
        if (!supports(command)) return
        try {
            val response = WsResponseFactory.pong()
            session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))
        } catch (ex: Exception) {
            logger.error("Failed to send pong response for sessionId=${session.id}", ex)
        }
    }

    override fun supports(command: WsCommand): Boolean = command is PingCommand
}


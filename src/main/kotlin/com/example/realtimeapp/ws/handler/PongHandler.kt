package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.model.dto.PongCommand
import com.example.realtimeapp.model.dto.WsCommand
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.WebSocketSession

/**
 * Handles PONG commands.
 */
@Service
class PongHandler : CommandHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun handle(userId: Long, session: WebSocketSession, command: WsCommand) {
        if (!supports(command)) return
        logger.trace("Received pong from sessionId=${session.id}")
    }

    override fun supports(command: WsCommand): Boolean = command is PongCommand
}


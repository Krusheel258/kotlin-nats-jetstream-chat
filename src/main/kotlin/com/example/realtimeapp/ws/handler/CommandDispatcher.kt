package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.model.dto.WsCommand
import com.example.realtimeapp.service.WsDeliveryService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.WebSocketSession

/**
 * Routes WebSocket commands to appropriate handlers.
 */
@Service
class CommandDispatcher(
    private val handlers: List<CommandHandler>,
    private val wsDeliveryService: WsDeliveryService
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun dispatch(userId: Long, session: WebSocketSession, command: WsCommand) {
        val handler = handlers.find { it.supports(command) }
        if (handler != null) {
            wsDeliveryService.updateHeartbeat(userId)
            handler.handle(userId, session, command)
        } else {
            logger.warn("No handler found for command: ${command::class.simpleName}")
        }
    }
}


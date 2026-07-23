package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.model.dto.WsCommand
import org.springframework.web.socket.WebSocketSession

/**
 * Interface for handling different WebSocket command types.
 */
interface CommandHandler {
    fun handle(userId: Long, session: WebSocketSession, command: WsCommand)
    fun supports(command: WsCommand): Boolean
}


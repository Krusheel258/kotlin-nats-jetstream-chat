package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.model.dto.WsCommand
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Parses incoming WebSocket messages into commands.
 */
@Service
class CommandParser(
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun parseCommand(payload: String): WsCommand? {
        return try {
            objectMapper.readValue(payload, WsCommand::class.java)
        } catch (ex: Exception) {
            logger.warn("Failed to parse WebSocket command: ${ex.message}")
            null
        }
    }
}


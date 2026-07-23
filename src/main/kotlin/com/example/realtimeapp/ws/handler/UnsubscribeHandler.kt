package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.exception.UnsubscriptionException
import com.example.realtimeapp.model.dto.UnsubscribeCommand
import com.example.realtimeapp.model.dto.WsCommand
import com.example.realtimeapp.service.WsDeliveryService
import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles UNSUBSCRIBE commands.
 */
@Service
class UnsubscribeHandler(
    private val wsDeliveryService: WsDeliveryService,
    private val objectMapper: ObjectMapper
) : CommandHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun handle(userId: Long, session: WebSocketSession, command: WsCommand) {
        if (!supports(command)) return
        val unsubscribeCmd = command as UnsubscribeCommand
        val topic = unsubscribeCmd.topic

        if (topic.isBlank()) {
            throw UnsubscriptionException("Topic cannot be empty", topic)
        }

        try {
            wsDeliveryService.unsubscribe(userId, topic)
            val response = WsResponseFactory.unsubscribed(topic)
            session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))
            logger.debug("User $userId unsubscribed from topic $topic")
        } catch (ex: Exception) {
            throw UnsubscriptionException("Failed to unsubscribe from topic $topic", topic, ex)
        }
    }

    override fun supports(command: WsCommand): Boolean = command is UnsubscribeCommand
}


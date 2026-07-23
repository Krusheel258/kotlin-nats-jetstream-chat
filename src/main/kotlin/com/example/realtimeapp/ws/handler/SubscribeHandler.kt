package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.exception.SubscriptionException
import com.example.realtimeapp.model.dto.SubscribeCommand
import com.example.realtimeapp.model.dto.WsCommand
import com.example.realtimeapp.service.WsDeliveryService
import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles SUBSCRIBE commands.
 */
@Service
class SubscribeHandler(
    private val wsDeliveryService: WsDeliveryService,
    private val objectMapper: ObjectMapper
) : CommandHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun handle(userId: Long, session: WebSocketSession, command: WsCommand) {
        if (!supports(command)) return
        val subscribeCmd = command as SubscribeCommand
        val topic = subscribeCmd.topic

        if (topic.isBlank()) {
            throw SubscriptionException("Topic cannot be empty", topic)
        }

        try {
            wsDeliveryService.subscribe(userId, topic)
            val response = WsResponseFactory.subscribed(topic)
            session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))
            logger.debug("User $userId subscribed to topic $topic")
        } catch (ex: Exception) {
            throw SubscriptionException("Failed to subscribe to topic $topic", topic, ex)
        }
    }

    override fun supports(command: WsCommand): Boolean = command is SubscribeCommand
}


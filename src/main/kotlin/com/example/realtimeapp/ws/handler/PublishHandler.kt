package com.example.realtimeapp.ws.handler

import com.example.realtimeapp.exception.MessagePublishingException
import com.example.realtimeapp.model.dto.PublishCommand
import com.example.realtimeapp.model.dto.WsCommand
import com.example.realtimeapp.service.PublisherService
import com.example.realtimeapp.ws.WsResponseFactory
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession

/**
 * Handles PUBLISH commands.
 */
@Service
class PublishHandler(
    private val publisherService: PublisherService,
    private val objectMapper: ObjectMapper
) : CommandHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun handle(userId: Long, session: WebSocketSession, command: WsCommand) {
        if (!supports(command)) return
        val publishCmd = command as PublishCommand
        val subject = publishCmd.subject
        val payload = publishCmd.payload

        if (subject.isBlank()) {
            throw MessagePublishingException("Subject cannot be empty", subject)
        }

        try {
            val jsonPayload = objectMapper.writeValueAsBytes(payload)
            publisherService.publishEvent(subject, jsonPayload)

            val response = WsResponseFactory.published(subject, "msg-${System.currentTimeMillis()}")
            session.sendMessage(TextMessage(objectMapper.writeValueAsString(response)))

            logger.info("Message published by userId=$userId to subject=$subject")
        } catch (ex: Exception) {
            throw MessagePublishingException("Failed to publish to subject $subject", subject, ex)
        }
    }

    override fun supports(command: WsCommand): Boolean = command is PublishCommand
}


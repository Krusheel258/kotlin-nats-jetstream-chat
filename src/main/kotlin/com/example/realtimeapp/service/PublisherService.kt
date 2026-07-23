package com.example.realtimeapp.service

import com.example.realtimeapp.exception.InvalidParameterException
import com.example.realtimeapp.exception.MessagePublishingException
import com.example.realtimeapp.exception.NatsErrorType
import com.example.realtimeapp.exception.NatsException
import io.nats.client.Connection
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

@Service
class PublisherService(
    private val natsConnection: Connection
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /**
     * Publishes an event to a NATS subject
     * @param subject The subject to publish to
     * @param data The message payload
     * @throws MessagePublishingException if publishing fails
     */
    fun publishEvent(subject: String, data: ByteArray): Boolean {
        if (data.isEmpty()) {
            logger.warn("Publishing empty data to subject=$subject")
        }
        return try {
            natsConnection.publish(subject, data)
            logger.debug("Published message to subject=$subject, size=${data.size}")
            true
        } catch (ex: IllegalStateException) {
            logger.error("NATS connection not established for subject=$subject", ex)
            throw NatsException(
                "NATS connection is not established",
                ex,
                NatsErrorType.CONNECTION_FAILED
            )
        } catch (ex: Exception) {
            logger.error("Failed to publish event to subject=$subject", ex)
            throw MessagePublishingException(
                "Failed to publish message to subject=$subject: ${ex.message}",
                subject,
                ex
            )
        }
    }
}

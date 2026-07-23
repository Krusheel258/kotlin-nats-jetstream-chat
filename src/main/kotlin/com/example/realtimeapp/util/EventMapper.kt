package com.example.realtimeapp.util

import com.example.realtimeapp.model.dto.BaseEventPayload
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class EventMapper(
    private val objectMapper: ObjectMapper
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun <T : BaseEventPayload> serialize(event: T): ByteArray {
        return try {
            objectMapper.writeValueAsBytes(event)
        } catch (ex: Exception) {
            logger.error("Failed to serialize event", ex)
            ByteArray(0)
        }
    }

    fun <T : BaseEventPayload> deserialize(data: ByteArray, clazz: Class<T>): T? {
        return try {
            objectMapper.readValue(data, clazz)
        } catch (ex: Exception) {
            logger.error("Failed to deserialize event", ex)
            null
        }
    }
}

package com.example.realtimeapp.model.dto

sealed interface WsEventData

data class WsResponse<T : WsEventData>(
    val status: String,
    val data: T,
    val timestamp: Long = System.currentTimeMillis()
)

data class ErrorData(
    val code: String,
    val message: String
) : WsEventData

data class PublishData(
    val subject: String,
    val messageId: String
) : WsEventData

data class TopicData(
    val topic: String
) : WsEventData

data class ConnectedData(
    val userId: Long,
    val sessionId: String
) : WsEventData

object PongData : WsEventData

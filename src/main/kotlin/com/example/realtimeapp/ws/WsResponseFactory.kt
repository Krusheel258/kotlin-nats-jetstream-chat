package com.example.realtimeapp.ws

import com.example.realtimeapp.model.dto.*

object WsResponseFactory {

    fun error(code: String, message: String): WsResponse<ErrorData> =
        WsResponse(
            status = "error",
            data = ErrorData(code, message)
        )

    fun published(subject: String, messageId: String): WsResponse<PublishData> =
        WsResponse(
            status = "published",
            data = PublishData(subject, messageId)
        )

    fun subscribed(topic: String): WsResponse<TopicData> =
        WsResponse(
            status = "subscribed",
            data = TopicData(topic)
        )

    fun unsubscribed(topic: String): WsResponse<TopicData> =
        WsResponse(
            status = "unsubscribed",
            data = TopicData(topic)
        )

    fun connected(userId: Long, sessionId: String): WsResponse<ConnectedData> =
        WsResponse(
            status = "connected",
            data = ConnectedData(userId, sessionId)
        )

    fun pong(): WsResponse<PongData> =
        WsResponse(
            status = "pong",
            data = PongData
        )
}

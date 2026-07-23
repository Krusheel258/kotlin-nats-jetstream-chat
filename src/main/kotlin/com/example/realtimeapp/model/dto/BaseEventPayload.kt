package com.example.realtimeapp.model.dto

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.PROPERTY,
    property = "eventType"
)
@JsonSubTypes(
    JsonSubTypes.Type(ChatEventPayload::class),
    JsonSubTypes.Type(PostEventPayload::class),
    JsonSubTypes.Type(CommentEventPayload::class)
)
sealed class BaseEventPayload

data class ChatEventPayload(
    val content: String,
    val userId: Long,
    val roomId: String,
    val createdAt: Long = System.currentTimeMillis()
) : BaseEventPayload()

data class PostEventPayload(
    val postId: String,
    val userId: Long,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
) : BaseEventPayload()

data class CommentEventPayload(
    val postId: String,
    val commentId: String,
    val userId: Long,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
) : BaseEventPayload()

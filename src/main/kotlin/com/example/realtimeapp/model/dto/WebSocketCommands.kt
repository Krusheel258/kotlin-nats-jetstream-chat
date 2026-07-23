package com.example.realtimeapp.model.dto

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo
import jakarta.validation.constraints.NotBlank

/**
 * Base sealed class for all incoming WS commands.
 * Uses case-insensitive action field matching.
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "action"
)
@JsonSubTypes(
    JsonSubTypes.Type(value = SubscribeCommand::class, name = "SUBSCRIBE"),
    JsonSubTypes.Type(value = UnsubscribeCommand::class, name = "UNSUBSCRIBE"),
    JsonSubTypes.Type(value = PublishCommand::class, name = "PUBLISH"),
    JsonSubTypes.Type(value = PingCommand::class, name = "PING"),
    JsonSubTypes.Type(value = PongCommand::class, name = "PONG")
)
sealed class WsCommand

@JsonIgnoreProperties(ignoreUnknown = true)
data class SubscribeCommand(
    @field:NotBlank val topic: String
) : WsCommand()

@JsonIgnoreProperties(ignoreUnknown = true)
data class UnsubscribeCommand(
    @field:NotBlank val topic: String
) : WsCommand()

@JsonIgnoreProperties(ignoreUnknown = true)
data class PublishCommand(
    @field:NotBlank val subject: String,
    val payload: Map<String, Any> = emptyMap()
) : WsCommand()

object PingCommand : WsCommand()
object PongCommand : WsCommand()

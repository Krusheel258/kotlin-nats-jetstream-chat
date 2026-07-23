package com.example.realtimeapp.exception

import org.springframework.http.HttpStatus

/**
 * Base application exception with structured error handling.
 * All domain exceptions should extend this class.
 */
abstract class ApplicationException(
    message: String,
    cause: Throwable? = null,
    val httpStatus: HttpStatus,
    val errorCode: String,
    val details: Map<String, Any> = emptyMap()
) : RuntimeException(message, cause)

// ==================== Validation & Input Errors ====================

class ValidationException(
    message: String,
    cause: Throwable? = null,
    errorCode: String = "VALIDATION_FAILED",
    details: Map<String, Any> = emptyMap()
) : ApplicationException(message, cause, HttpStatus.BAD_REQUEST, errorCode, details)

class DtoValidationException(
    message: String,
    val fieldErrors: Map<String, String>,
    cause: Throwable? = null
) : ApplicationException(message, cause, HttpStatus.BAD_REQUEST, "DTO_VALIDATION_FAILED", fieldErrors)


class InvalidParameterException(
    message: String,
    val paramName: String,
    cause: Throwable? = null
) : ApplicationException(message, cause, HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", mapOf("parameter" to paramName))

// ==================== Authentication & Authorization ====================

class AuthenticationException(
    message: String,
    cause: Throwable? = null,
    errorCode: String = "AUTHENTICATION_FAILED"
) : ApplicationException(message, cause, HttpStatus.UNAUTHORIZED, errorCode)

class JwtException(
    message: String,
    cause: Throwable? = null,
    val jwtErrorType: JwtErrorType = JwtErrorType.UNKNOWN
) : ApplicationException(
    message,
    cause,
    HttpStatus.UNAUTHORIZED,
    "JWT_VALIDATION_FAILED",
    mapOf("type" to jwtErrorType.name)
)

enum class JwtErrorType {
    EXPIRED, INVALID_SIGNATURE, MALFORMED, UNSUPPORTED, MISSING_CLAIMS, UNKNOWN
}

// ==================== WebSocket Errors ====================

class WebSocketException(
    message: String,
    cause: Throwable? = null,
    val wsErrorCode: String = "WS_ERROR"
) : ApplicationException(message, cause, HttpStatus.BAD_REQUEST, wsErrorCode)

class WebSocketConnectionException(
    message: String,
    cause: Throwable? = null
) : ApplicationException(message, cause, HttpStatus.BAD_REQUEST, "WS_CONNECTION_FAILED")

class SubscriptionException(
    message: String,
    val topic: String? = null,
    cause: Throwable? = null
) : ApplicationException(
    message,
    cause,
    HttpStatus.BAD_REQUEST,
    "SUBSCRIPTION_FAILED",
    mapOf("topic" to (topic ?: "unknown"))
)

class UnsubscriptionException(
    message: String,
    val topic: String? = null,
    cause: Throwable? = null
) : ApplicationException(
    message,
    cause,
    HttpStatus.BAD_REQUEST,
    "UNSUBSCRIPTION_FAILED",
    mapOf("topic" to (topic ?: "unknown"))
)

// ==================== Message Broker Errors (NATS/JetStream) ====================

class NatsException(
    message: String,
    cause: Throwable? = null,
    val natsErrorType: NatsErrorType = NatsErrorType.UNKNOWN
) : ApplicationException(
    message,
    cause,
    HttpStatus.SERVICE_UNAVAILABLE,
    "NATS_ERROR",
    mapOf("type" to natsErrorType.name)
)

enum class NatsErrorType {
    CONNECTION_FAILED, PUBLISH_FAILED, SUBSCRIBE_FAILED, CONSUMER_SETUP_FAILED,
    STREAM_NOT_FOUND, MESSAGE_LOST, UNKNOWN
}

class MessagePublishingException(
    message: String,
    val subject: String,
    cause: Throwable? = null
) : ApplicationException(
    message,
    cause,
    HttpStatus.SERVICE_UNAVAILABLE,
    "MESSAGE_PUBLISHING_FAILED",
    mapOf("subject" to subject)
)

class MessageDeliveryException(
    message: String,
    val subject: String? = null,
    cause: Throwable? = null
) : ApplicationException(
    message,
    cause,
    HttpStatus.SERVICE_UNAVAILABLE,
    "MESSAGE_DELIVERY_FAILED",
    mapOf("subject" to (subject ?: "unknown"))
)

// ==================== Redis/Cache Errors ====================

class CacheException(
    message: String,
    cause: Throwable? = null,
    val cacheErrorType: CacheErrorType = CacheErrorType.UNKNOWN
) : ApplicationException(
    message,
    cause,
    HttpStatus.SERVICE_UNAVAILABLE,
    "CACHE_ERROR",
    mapOf("type" to cacheErrorType.name)
)

enum class CacheErrorType {
    CONNECTION_FAILED, READ_FAILED, WRITE_FAILED, SERIALIZATION_FAILED, UNKNOWN
}

class RedisConnectionException(
    message: String,
    cause: Throwable? = null
) : ApplicationException(message, cause, HttpStatus.SERVICE_UNAVAILABLE, "REDIS_CONNECTION_FAILED")

class SessionStorageException(
    message: String,
    val userId: Long? = null,
    cause: Throwable? = null
) : ApplicationException(
    message,
    cause,
    HttpStatus.SERVICE_UNAVAILABLE,
    "SESSION_STORAGE_FAILED",
    mapOf("userId" to (userId?.toString() ?: "unknown"))
)

enum class DbErrorType {
    CONNECTION_FAILED, QUERY_FAILED, TRANSACTION_FAILED, CONSTRAINT_VIOLATION, UNKNOWN
}


// ==================== Configuration Errors ====================


class InitializationException(
    message: String,
    cause: Throwable? = null
) : ApplicationException(message, cause, HttpStatus.INTERNAL_SERVER_ERROR, "INITIALIZATION_ERROR")

// ==================== Concurrency Errors ====================


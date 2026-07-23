package com.example.realtimeapp.model.dto

import java.time.LocalDateTime

data class ErrorResponse(
    val timestamp: LocalDateTime,
    val status: Int,
    val error: String?,
    val errorCode: String,
    val message: String,
    val path: String,
    val correlationId: String,
    val details: Any? = null
)



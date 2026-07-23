package com.example.realtimeapp.model.dto

data class SessionMetadata(
    val userId: Long,
    val sessionId: String,
    val remoteAddress: String?,
    val connectedAt: Long,
    val serverInstance: String
)

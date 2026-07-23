package com.example.realtimeapp.model.dto

data class ValidationErrorResponse(
    val message: String,
    val status: Int,
    val validationErrors: Map<String, List<String>>,
    val traceId: String?
)

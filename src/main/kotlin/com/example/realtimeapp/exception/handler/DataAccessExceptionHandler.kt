package com.example.realtimeapp.exception.handler

import com.example.realtimeapp.model.dto.ErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.context.request.WebRequest
import java.time.LocalDateTime
import java.util.*

/**
 * Handles database and data access exceptions.
 */
@Service
class DataAccessExceptionHandler {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun handleDataAccessException(
        ex: DataAccessException,
        request: WebRequest
    ): ResponseEntity<ErrorResponse> {
        val correlationId = UUID.randomUUID().toString()
        logger.error("[$correlationId] Database access error: ${ex.message}", ex)

        val response = ErrorResponse(
            timestamp = LocalDateTime.now(),
            status = HttpStatus.INTERNAL_SERVER_ERROR.value(),
            error = HttpStatus.INTERNAL_SERVER_ERROR.reasonPhrase,
            errorCode = "DATA_ACCESS_ERROR",
            message = "Database operation failed. Please try again later.",
            path = request.getDescription(false).removePrefix("uri="),
            correlationId = correlationId
        )
        return ResponseEntity(response, HttpStatus.INTERNAL_SERVER_ERROR)
    }
}


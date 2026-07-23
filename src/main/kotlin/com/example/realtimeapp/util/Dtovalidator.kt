package com.example.realtimeapp.util

import com.example.realtimeapp.exception.DtoValidationException
import jakarta.validation.Validator
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

@Component
class DtoValidator(private val validator: Validator) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun <T> validate(dto: T): ValidationResult {
        val violations = validator.validate(dto)

        return if (violations.isEmpty()) {
            ValidationResult.valid()
        } else {
            val errors = violations.associate { violation ->
                violation.propertyPath.toString() to (violation.message ?: "Validation failed")
            }
            logger.warn("Validation failed for ${dto?.javaClass?.simpleName}: $errors")
            ValidationResult.invalid(errors)
        }
    }

    fun <T> validateAndThrow(dto: T) {
        val result = validate(dto)
        if (!result.isValid) {
            throw DtoValidationException(
                "Validation failed: ${result.errors.entries.joinToString(", ") { "${it.key}=${it.value}" }}",
                result.errors
            )
        }
    }

}

data class ValidationResult(
    val isValid: Boolean,
    val errors: Map<String, String> = emptyMap()
) {
    companion object {
        fun valid() = ValidationResult(true)
        fun invalid(errors: Map<String, String>) = ValidationResult(false, errors)
    }
}


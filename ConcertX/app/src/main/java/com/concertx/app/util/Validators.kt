package com.concertx.app.util

/**
 * Outcome of validating user input.
 */
sealed class ValidationResult {
    object Valid : ValidationResult()
    data class Invalid(val message: String) : ValidationResult()
}

/**
 * Pure Kotlin input validators usable across Android UI and JVM unit tests.
 */
object Validators {

    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private const val MIN_PASSWORD_LENGTH = 5
    private const val OTP_LENGTH = 6
    private val PHONE_LENGTH_RANGE = 10..13

    /**
     * Validates login credentials for non-blank username and password.
     */
    fun validateLogin(username: String, password: String): ValidationResult {
        if (username.isBlank()) {
            return ValidationResult.Invalid("Username is required.")
        }
        if (password.isBlank()) {
            return ValidationResult.Invalid("Password is required.")
        }
        return ValidationResult.Valid
    }

    /**
     * Validates registration fields against length, email format, and phone digit constraints.
     */
    fun validateRegister(
        username: String,
        password: String,
        email: String,
        phone: String
    ): ValidationResult {
        if (username.isBlank()) {
            return ValidationResult.Invalid("Username is required.")
        }
        if (password.isBlank()) {
            return ValidationResult.Invalid("Password is required.")
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return ValidationResult.Invalid("Password must be at least $MIN_PASSWORD_LENGTH characters.")
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isEmpty()) {
            return ValidationResult.Invalid("Email is required.")
        }
        if (!EMAIL_REGEX.matches(cleanEmail)) {
            return ValidationResult.Invalid("Enter a valid email address.")
        }
        val cleanPhone = phone.trim()
        if (cleanPhone.isEmpty()) {
            return ValidationResult.Invalid("Phone number is required.")
        }
        if (!cleanPhone.all { it.isDigit() } || cleanPhone.length !in PHONE_LENGTH_RANGE) {
            return ValidationResult.Invalid("Phone number must be 10 to 13 digits.")
        }
        return ValidationResult.Valid
    }

    /**
     * Validates a 6-digit numeric OTP [code].
     */
    fun validateOtp(code: String): ValidationResult {
        val cleanCode = code.trim()
        if (cleanCode.isEmpty()) {
            return ValidationResult.Invalid("OTP code is required.")
        }
        if (cleanCode.length != OTP_LENGTH || !cleanCode.all { it.isDigit() }) {
            return ValidationResult.Invalid("OTP must be a 6-digit code.")
        }
        return ValidationResult.Valid
    }

    /**
     * Validates ticket purchase [rawQty] against [availableStock].
     */
    fun validatePurchaseQuantity(rawQty: String, availableStock: Int): ValidationResult {
        val cleanQty = rawQty.trim()
        if (cleanQty.isEmpty()) {
            return ValidationResult.Invalid("Quantity is required.")
        }
        val qty = cleanQty.toIntOrNull()
            ?: return ValidationResult.Invalid("Quantity must be a valid whole number.")
        if (qty <= 0) {
            return ValidationResult.Invalid("Quantity must be greater than 0.")
        }
        if (qty > availableStock) {
            return ValidationResult.Invalid(
                if (availableStock <= 0) "Tickets are sold out."
                else "Only $availableStock tickets available."
            )
        }
        return ValidationResult.Valid
    }

    /**
     * Validates an updated ticket [rawQty] given the existing [oldQty] and remaining [currentStock].
     */
    fun validateUpdateQuantity(rawQty: String, oldQty: Int, currentStock: Int): ValidationResult {
        val cleanQty = rawQty.trim()
        if (cleanQty.isEmpty()) {
            return ValidationResult.Invalid("Quantity is required.")
        }
        val qty = cleanQty.toIntOrNull()
            ?: return ValidationResult.Invalid("Quantity must be a valid whole number.")
        if (qty <= 0) {
            return ValidationResult.Invalid("Quantity must be greater than 0.")
        }
        if (qty.toLong() - oldQty.toLong() > currentStock.toLong()) {
            val maxAllowed = oldQty.toLong() + currentStock.toLong()
            return ValidationResult.Invalid("Maximum allowed quantity is $maxAllowed.")
        }
        return ValidationResult.Valid
    }

    /**
     * Returns `true` when [rawQty] represents a valid purchase quantity within [availableStock].
     */
    fun isValidPurchaseInput(rawQty: String, availableStock: Int): Boolean =
        validatePurchaseQuantity(rawQty, availableStock) is ValidationResult.Valid
}

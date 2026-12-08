package com.concertx.app.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    @Test
    fun validateLogin_checksNonBlankCredentials() {
        assertTrue(Validators.validateLogin("axel", "pass123") is ValidationResult.Valid)
        assertTrue(Validators.validateLogin("   ", "pass123") is ValidationResult.Invalid)
        assertTrue(Validators.validateLogin("axel", "") is ValidationResult.Invalid)
    }

    @Test
    fun validateRegister_validAndBoundaryInputs() {
        assertTrue(
            Validators.validateRegister("axel", "12345", "axel@example.com", "0812345678")
                is ValidationResult.Valid
        )
        assertTrue(
            Validators.validateRegister("axel", "12345", "axel@example.co.id", "6281234567890")
                is ValidationResult.Valid
        )
    }

    @Test
    fun validateRegister_rejectsInvalidFields() {
        assertTrue(Validators.validateRegister("", "12345", "a@b.com", "0812345678") is ValidationResult.Invalid)
        assertTrue(Validators.validateRegister("axel", "1234", "a@b.com", "0812345678") is ValidationResult.Invalid)
        assertTrue(Validators.validateRegister("axel", "     ", "a@b.com", "0812345678") is ValidationResult.Invalid)

        val badEmails = listOf("", "plain", "@b.com", "a@b", "a@.com", "a@b.", "a b@c.com")
        for (email in badEmails) {
            assertTrue(
                "Expected invalid email '$email'",
                Validators.validateRegister("axel", "12345", email, "0812345678") is ValidationResult.Invalid
            )
        }

        val badPhones = listOf("", "123456789", "12345678901234", "+628123456789", "0812-345-678", "0812abc678")
        for (phone in badPhones) {
            assertTrue(
                "Expected invalid phone '$phone'",
                Validators.validateRegister("axel", "12345", "a@b.com", phone) is ValidationResult.Invalid
            )
        }
    }

    @Test
    fun validateOtp_requiresSixDigits() {
        assertTrue(Validators.validateOtp("004219") is ValidationResult.Valid)
        assertTrue(Validators.validateOtp("") is ValidationResult.Invalid)
        assertTrue(Validators.validateOtp("12345") is ValidationResult.Invalid)
        assertTrue(Validators.validateOtp("1234567") is ValidationResult.Invalid)
        assertTrue(Validators.validateOtp("12ab56") is ValidationResult.Invalid)
    }

    @Test
    fun validatePurchaseQuantity_and_isValidPurchaseInput() {
        assertTrue(Validators.validatePurchaseQuantity("1", 5) is ValidationResult.Valid)
        assertTrue(Validators.validatePurchaseQuantity("5", 5) is ValidationResult.Valid)
        assertTrue(Validators.isValidPurchaseInput("3", 5))

        assertTrue(Validators.validatePurchaseQuantity("", 5) is ValidationResult.Invalid)
        assertTrue(Validators.validatePurchaseQuantity("0", 5) is ValidationResult.Invalid)
        assertTrue(Validators.validatePurchaseQuantity("-1", 5) is ValidationResult.Invalid)
        assertTrue(Validators.validatePurchaseQuantity("two", 5) is ValidationResult.Invalid)
        assertTrue(Validators.validatePurchaseQuantity("6", 5) is ValidationResult.Invalid)
        assertTrue(Validators.validatePurchaseQuantity("1", 0) is ValidationResult.Invalid)

        assertFalse(Validators.isValidPurchaseInput("0", 5))
        assertFalse(Validators.isValidPurchaseInput("6", 5))
    }

    @Test
    fun validateUpdateQuantity_respectsOldQtyAndRemainingStock() {
        assertTrue(Validators.validateUpdateQuantity("1", oldQty = 3, currentStock = 0) is ValidationResult.Valid)
        assertTrue(Validators.validateUpdateQuantity("3", oldQty = 3, currentStock = 0) is ValidationResult.Valid)
        assertTrue(Validators.validateUpdateQuantity("5", oldQty = 2, currentStock = 3) is ValidationResult.Valid)

        assertTrue(Validators.validateUpdateQuantity("6", oldQty = 2, currentStock = 3) is ValidationResult.Invalid)
        assertTrue(Validators.validateUpdateQuantity("0", oldQty = 2, currentStock = 3) is ValidationResult.Invalid)
        assertTrue(Validators.validateUpdateQuantity("-2", oldQty = 2, currentStock = 3) is ValidationResult.Invalid)
        assertTrue(Validators.validateUpdateQuantity("abc", oldQty = 2, currentStock = 3) is ValidationResult.Invalid)
        assertTrue(Validators.validateUpdateQuantity("", oldQty = 2, currentStock = 3) is ValidationResult.Invalid)
    }
}

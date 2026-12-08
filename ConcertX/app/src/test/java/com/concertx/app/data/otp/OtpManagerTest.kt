package com.concertx.app.data.otp

import com.concertx.app.util.AppResult
import java.security.SecureRandom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpManagerTest {

    @Test
    fun issueOtp_zeroPadsSixDigits_andTracksSessionState() {
        var now = 1_000_000L
        val fixedRandom = object : SecureRandom() {
            override fun nextInt(bound: Int): Int = 7
        }
        val manager = OtpManager(clock = { now }, random = fixedRandom)

        val code = manager.issueOtp(userId = 42, phoneNumber = "081234567890")

        assertEquals("000007", code)
        assertEquals("081234567890", manager.getPendingPhoneNumber())
        assertEquals(30, manager.remainingCooldownSeconds())
        assertEquals(OtpManager.MAX_RESEND_ATTEMPTS, manager.remainingResendAttempts())
    }

    @Test
    fun verifyOtp_succeedsWithinExpiry_andClearsState() {
        var now = 1_000_000L
        val manager = OtpManager(clock = { now })
        val code = manager.issueOtp(userId = 9, phoneNumber = "081234567890")

        now += OtpManager.EXPIRY_MILLIS
        val result = manager.verifyOtp(code)

        assertEquals(AppResult.Success(9), result)
        assertNull(manager.getPendingPhoneNumber())
        assertEquals(0, manager.remainingResendAttempts())
        assertEquals(0, manager.remainingCooldownSeconds())
        assertTrue(manager.verifyOtp(code) is AppResult.Error)
    }

    @Test
    fun verifyOtp_handlesBlankWrongAndExpiredCodes() {
        var now = 1_000_000L
        val manager = OtpManager(clock = { now })
        val code = manager.issueOtp(userId = 5, phoneNumber = "081234567890")

        assertTrue(manager.verifyOtp("   ") is AppResult.Error)

        val wrongResult = manager.verifyOtp("999999".takeIf { it != code } ?: "888888")
        assertTrue(wrongResult is AppResult.Error)
        assertEquals("081234567890", manager.getPendingPhoneNumber())

        now += OtpManager.EXPIRY_MILLIS + 1L
        val expiredResult = manager.verifyOtp(code)
        assertTrue(expiredResult is AppResult.Error)
    }

    @Test
    fun resendOtp_enforcesCooldownAndMaxAttempts_andResetsExpiryWindow() {
        var now = 1_000_000L
        var nextValue = 100
        val sequenceRandom = object : SecureRandom() {
            override fun nextInt(bound: Int): Int = nextValue++
        }
        val manager = OtpManager(clock = { now }, random = sequenceRandom)

        assertTrue(manager.resendOtp() is AppResult.Error)

        val initialCode = manager.issueOtp(userId = 7, phoneNumber = "081234567890")
        assertEquals("000100", initialCode)

        now += OtpManager.RESEND_COOLDOWN_MILLIS - 1L
        assertEquals(1, manager.remainingCooldownSeconds())
        assertTrue(manager.resendOtp() is AppResult.Error)

        // Attempt 1
        now += 1L
        assertEquals(0, manager.remainingCooldownSeconds())
        val resend1 = manager.resendOtp()
        assertEquals(AppResult.Success("000101"), resend1)
        assertEquals(2, manager.remainingResendAttempts())

        // Attempt 2
        now += OtpManager.RESEND_COOLDOWN_MILLIS
        val resend2 = manager.resendOtp()
        assertEquals(AppResult.Success("000102"), resend2)
        assertEquals(1, manager.remainingResendAttempts())

        // Attempt 3
        now += OtpManager.RESEND_COOLDOWN_MILLIS
        val resend3 = manager.resendOtp()
        assertEquals(AppResult.Success("000103"), resend3)
        assertEquals(0, manager.remainingResendAttempts())

        // Attempt 4 exceeds MAX_RESEND_ATTEMPTS
        now += OtpManager.RESEND_COOLDOWN_MILLIS
        assertTrue(manager.resendOtp() is AppResult.Error)

        // New code remains valid for EXPIRY_MILLIS from last resend
        now += OtpManager.EXPIRY_MILLIS - OtpManager.RESEND_COOLDOWN_MILLIS
        assertEquals(AppResult.Success(7), manager.verifyOtp("000103"))
    }

    @Test
    fun clear_resetsActiveChallenge() {
        var now = 1_000_000L
        val manager = OtpManager(clock = { now })
        val code = manager.issueOtp(userId = 3, phoneNumber = "081234567890")

        manager.clear()

        assertNull(manager.getPendingPhoneNumber())
        assertEquals(0, manager.remainingCooldownSeconds())
        assertEquals(0, manager.remainingResendAttempts())
        assertTrue(manager.verifyOtp(code) is AppResult.Error)
        assertTrue(manager.resendOtp() is AppResult.Error)
    }
}

package com.concertx.app.data.otp

import com.concertx.app.util.AppResult
import java.security.SecureRandom
import java.util.Locale

/**
 * Stateful in-memory 2FA OTP lifecycle manager handling generation, expiry, cooldown, and resend limits.
 */
class OtpManager(
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom()
) {

    private var pendingUserId: Int? = null
    private var pendingPhoneNumber: String? = null
    private var currentCode: String? = null
    private var lastSentAtMillis: Long = 0L
    private var resendCount: Int = 0

    /**
     * Starts a new OTP challenge for [userId] and [phoneNumber], resetting resend count and returning the 6-digit code.
     */
    @Synchronized
    fun issueOtp(userId: Int, phoneNumber: String): String {
        val code = generateCode()
        pendingUserId = userId
        pendingPhoneNumber = phoneNumber
        currentCode = code
        lastSentAtMillis = clock()
        resendCount = 0
        return code
    }

    /**
     * Generates and returns a new OTP code when a challenge is active, cooldown elapsed, and resend limit not exceeded.
     */
    @Synchronized
    fun resendOtp(): AppResult<String> {
        if (pendingUserId == null || pendingPhoneNumber == null || currentCode == null) {
            return AppResult.Error("No active OTP session.")
        }
        if (resendCount >= MAX_RESEND_ATTEMPTS) {
            return AppResult.Error("Maximum OTP resend attempts reached.")
        }
        val now = clock()
        val elapsed = now - lastSentAtMillis
        if (elapsed < RESEND_COOLDOWN_MILLIS) {
            val remainingSec = millisToCeilSeconds(RESEND_COOLDOWN_MILLIS - elapsed)
            return AppResult.Error("Please wait ${remainingSec}s before resending OTP.")
        }
        val newCode = generateCode()
        currentCode = newCode
        lastSentAtMillis = now
        resendCount += 1
        return AppResult.Success(newCode)
    }

    /**
     * Verifies [inputCode] against the active OTP challenge, clearing state and returning `userId` on success.
     */
    @Synchronized
    fun verifyOtp(inputCode: String): AppResult<Int> {
        val cleanCode = inputCode.trim()
        if (cleanCode.isEmpty()) {
            return AppResult.Error("OTP code is required.")
        }
        val userId = pendingUserId
        val expectedCode = currentCode
        if (userId == null || expectedCode == null) {
            return AppResult.Error("No active OTP session.")
        }
        val now = clock()
        if (now - lastSentAtMillis > EXPIRY_MILLIS) {
            return AppResult.Error("OTP code has expired. Please resend a new code.")
        }
        if (cleanCode != expectedCode) {
            return AppResult.Error("Invalid OTP code.")
        }
        clear()
        return AppResult.Success(userId)
    }

    /**
     * Returns remaining cooldown time in whole seconds before [resendOtp] is allowed, or `0` when ready.
     */
    @Synchronized
    fun remainingCooldownSeconds(): Int {
        if (currentCode == null) return 0
        val remainingMillis = RESEND_COOLDOWN_MILLIS - (clock() - lastSentAtMillis)
        return if (remainingMillis <= 0L) 0 else millisToCeilSeconds(remainingMillis)
    }

    /**
     * Returns the number of resend attempts left for the active challenge, or `0` if none is active.
     */
    @Synchronized
    fun remainingResendAttempts(): Int {
        if (currentCode == null) return 0
        return (MAX_RESEND_ATTEMPTS - resendCount).coerceAtLeast(0)
    }

    /**
     * Returns the phone number for the currently pending OTP challenge, or `null` if none is active.
     */
    @Synchronized
    fun getPendingPhoneNumber(): String? = pendingPhoneNumber

    /**
     * Clears any pending OTP challenge state.
     */
    @Synchronized
    fun clear() {
        pendingUserId = null
        pendingPhoneNumber = null
        currentCode = null
        lastSentAtMillis = 0L
        resendCount = 0
    }

    private fun generateCode(): String =
        String.format(Locale.US, "%06d", random.nextInt(1_000_000))

    private fun millisToCeilSeconds(millis: Long): Int =
        ((millis + 999L) / 1000L).toInt()

    companion object {
        const val EXPIRY_MILLIS = 180_000L
        const val RESEND_COOLDOWN_MILLIS = 30_000L
        const val MAX_RESEND_ATTEMPTS = 3
    }
}

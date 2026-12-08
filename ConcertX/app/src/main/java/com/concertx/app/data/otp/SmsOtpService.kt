package com.concertx.app.data.otp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * Outcome of attempting to dispatch an OTP code via SMS.
 */
data class SmsDispatchResult(
    val sentViaSmsManager: Boolean,
    val debugOtpCode: String,
    val statusMessage: String
)

/**
 * Contract for sending OTP verification messages to a user's phone number.
 */
interface OtpDispatcher {
    fun sendOtp(phoneNumber: String, otpCode: String): SmsDispatchResult
}

/**
 * Sends OTP codes via [SmsManager] when `SEND_SMS` permission and telephony are available,
 * gracefully falling back to debug OTP metadata for emulator/no-SIM environments.
 */
class SmsOtpService(context: Context) : OtpDispatcher {

    private val appContext = context.applicationContext

    override fun sendOtp(phoneNumber: String, otpCode: String): SmsDispatchResult {
        Log.d(TAG, "Dispatching OTP $otpCode to $phoneNumber")

        if (phoneNumber.isBlank()) {
            return SmsDispatchResult(
                sentViaSmsManager = false,
                debugOtpCode = otpCode,
                statusMessage = "Missing phone number; using debug OTP fallback."
            )
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            Log.d(TAG, "SEND_SMS permission not granted; returning debug OTP.")
            return SmsDispatchResult(
                sentViaSmsManager = false,
                debugOtpCode = otpCode,
                statusMessage = "SMS permission not granted. Debug OTP: $otpCode"
            )
        }

        return try {
            val smsManager: SmsManager? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }

            if (smsManager == null) {
                Log.d(TAG, "SmsManager unavailable; returning debug OTP.")
                SmsDispatchResult(
                    sentViaSmsManager = false,
                    debugOtpCode = otpCode,
                    statusMessage = "SMS service unavailable. Debug OTP: $otpCode"
                )
            } else {
                val message = "Your ConcertX verification code is $otpCode. Valid for 3 minutes."
                smsManager.sendTextMessage(phoneNumber, null, message, null, null)
                SmsDispatchResult(
                    sentViaSmsManager = true,
                    debugOtpCode = otpCode,
                    statusMessage = "OTP sent via SMS to $phoneNumber."
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "SmsManager dispatch failed (${e.message}); returning debug OTP.")
            SmsDispatchResult(
                sentViaSmsManager = false,
                debugOtpCode = otpCode,
                statusMessage = "SMS unavailable (${e.message ?: "unknown error"}). Debug OTP: $otpCode"
            )
        }
    }

    companion object {
        private const val TAG = "ConcertX_OTP"
    }
}

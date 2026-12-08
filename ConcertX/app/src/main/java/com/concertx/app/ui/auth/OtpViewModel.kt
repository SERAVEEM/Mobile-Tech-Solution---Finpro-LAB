package com.concertx.app.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ViewModel coordinating 2FA OTP verification, resend limits, and cooldown countdown updates.
 */
class OtpViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _verifyResult = MutableLiveData<Event<AppResult<UserEntity>>>()
    val verifyResult: LiveData<Event<AppResult<UserEntity>>> = _verifyResult

    private val _resendResult = MutableLiveData<Event<AppResult<SmsDispatchResult>>>()
    val resendResult: LiveData<Event<AppResult<SmsDispatchResult>>> = _resendResult

    private val _cooldownSeconds = MutableLiveData(authRepository.remainingCooldownSeconds())
    val cooldownSeconds: LiveData<Int> = _cooldownSeconds

    private val _remainingResendAttempts = MutableLiveData(authRepository.remainingResendAttempts())
    val remainingResendAttempts: LiveData<Int> = _remainingResendAttempts

    private var tickerJob: Job? = null
    private var isVerifying = false

    /** Returns the phone number associated with the active OTP challenge, or null. */
    fun getPendingPhoneNumber(): String? = authRepository.getPendingPhoneNumber()

    /**
     * Refreshes OTP cooldown/resend state and ticks [cooldownSeconds] down once per second until 0.
     */
    fun startCooldownTicker() {
        tickerJob?.cancel()
        _remainingResendAttempts.value = authRepository.remainingResendAttempts()
        var remaining = authRepository.remainingCooldownSeconds()
        _cooldownSeconds.value = remaining
        if (remaining <= 0) return

        tickerJob = viewModelScope.launch {
            // ponytail: cap each step by (remaining - 1) so virtual-time tests terminate even with real-clock OtpManager
            while (coroutineContext.isActive && remaining > 0) {
                delay(1000L)
                if (!coroutineContext.isActive) break
                remaining = minOf(remaining - 1, authRepository.remainingCooldownSeconds())
                    .coerceAtLeast(0)
                _cooldownSeconds.value = remaining
            }
        }
    }

    /**
     * Verifies [code] against the pending OTP challenge and cancels the cooldown ticker on success.
     */
    fun verifyOtp(code: String) {
        if (isVerifying) return
        isVerifying = true
        viewModelScope.launch {
            try {
                val result = authRepository.verifyOtp(code)
                if (result is AppResult.Success) {
                    tickerJob?.cancel()
                    _cooldownSeconds.value = 0
                    _remainingResendAttempts.value = authRepository.remainingResendAttempts()
                }
                _verifyResult.value = Event(result)
            } finally {
                isVerifying = false
            }
        }
    }

    /**
     * Requests a fresh OTP code, updates remaining attempts, and restarts the cooldown ticker on success.
     */
    fun resendOtp() {
        val result = authRepository.resendOtp()
        _remainingResendAttempts.value = authRepository.remainingResendAttempts()
        _resendResult.value = Event(result)
        if (result is AppResult.Success) {
            startCooldownTicker()
        }
    }

    override fun onCleared() {
        tickerJob?.cancel()
        super.onCleared()
    }
}

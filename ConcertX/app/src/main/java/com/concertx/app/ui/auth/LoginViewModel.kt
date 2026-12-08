package com.concertx.app.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.LoginOtpChallenge
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import kotlinx.coroutines.launch

/**
 * ViewModel managing credential sign-in and 2FA OTP challenge initiation.
 */
class LoginViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _loginResult = MutableLiveData<Event<AppResult<LoginOtpChallenge>>>()
    val loginResult: LiveData<Event<AppResult<LoginOtpChallenge>>> = _loginResult

    /** Returns whether an authenticated user session is already active. */
    fun isLoggedIn(): Boolean = authRepository.isLoggedIn()

    /**
     * Validates and submits [username] and [password], guarding against concurrent requests.
     */
    fun login(username: String, password: String) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                val result = authRepository.login(username, password)
                _loginResult.value = Event(result)
            } finally {
                _isLoading.value = false
            }
        }
    }
}

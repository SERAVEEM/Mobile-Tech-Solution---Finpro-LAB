package com.concertx.app.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import kotlinx.coroutines.launch

/**
 * ViewModel managing user account registration.
 */
class RegisterViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _registerResult = MutableLiveData<Event<AppResult<Unit>>>()
    val registerResult: LiveData<Event<AppResult<Unit>>> = _registerResult

    /**
     * Registers a new user account, guarding against concurrent submissions while loading.
     */
    fun register(username: String, password: String, email: String, phone: String) {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                val result = authRepository.register(username, password, email, phone)
                _registerResult.value = Event(result)
            } finally {
                _isLoading.value = false
            }
        }
    }
}

package com.concertx.app.ui.profile

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.ui.common.Event
import kotlinx.coroutines.launch

/**
 * ViewModel exposing the signed-in user's profile and logout action.
 */
class ProfileViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _user = MutableLiveData<UserEntity?>()
    val user: LiveData<UserEntity?> = _user

    private val _loggedOutEvent = MutableLiveData<Event<Unit>>()
    val loggedOutEvent: LiveData<Event<Unit>> = _loggedOutEvent

    /** Loads the currently logged-in user profile into [user]. */
    fun loadProfile() {
        viewModelScope.launch {
            _user.value = authRepository.getCurrentUser()
        }
    }

    /** Clears the persisted session and emits [loggedOutEvent]. */
    fun logout() {
        authRepository.logout()
        _user.value = null
        _loggedOutEvent.value = Event(Unit)
    }
}

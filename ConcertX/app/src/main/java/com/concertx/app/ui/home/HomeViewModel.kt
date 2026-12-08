package com.concertx.app.ui.home

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.ConcertRepository
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import kotlinx.coroutines.launch

/**
 * ViewModel exposing city-filtered concerts, greeting state, and initial Seed-Once catalog sync.
 */
class HomeViewModel(
    private val concertRepository: ConcertRepository,
    private val authRepository: AuthRepository? = null
) : ViewModel() {

    private val allConcerts: LiveData<List<ConcertEntity>> = concertRepository.getAllConcerts()

    private val _selectedCity = MutableLiveData<String?>(null)
    val selectedCity: LiveData<String?> = _selectedCity

    val concerts: LiveData<List<ConcertEntity>> = MediatorLiveData<List<ConcertEntity>>().apply {
        fun filterConcerts() {
            val list = allConcerts.value.orEmpty()
            val city = _selectedCity.value
            value = if (city.isNullOrBlank()) {
                list
            } else {
                list.filter { it.city.equals(city.trim(), ignoreCase = true) }
            }
        }
        addSource(allConcerts) { filterConcerts() }
        addSource(_selectedCity) { filterConcerts() }
    }

    private val _greetingUsername = MutableLiveData<String?>()
    val greetingUsername: LiveData<String?> = _greetingUsername

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<Event<String>>()
    val errorMessage: LiveData<Event<String>> = _errorMessage

    /**
     * Syncs the concert catalog from remote if empty locally, preventing duplicate concurrent calls.
     */
    fun syncConcertsIfNeeded() {
        if (_isLoading.value == true) return
        _isLoading.value = true
        viewModelScope.launch {
            try {
                val result = concertRepository.syncConcertsIfNeeded()
                if (result is AppResult.Error) {
                    _errorMessage.value = Event(result.message)
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /** Updates the active city filter ([city] null or blank selects all cities). */
    fun selectCity(city: String?) {
        if (_selectedCity.value != city) {
            _selectedCity.value = city
        }
    }

    /** Loads the authenticated user's username for the greeting header if an auth repository is available. */
    fun loadGreeting() {
        val repository = authRepository ?: return
        viewModelScope.launch {
            _greetingUsername.value = repository.getCurrentUser()?.username
        }
    }
}

package com.concertx.app.ui.detail

import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.ConcertRepository
import com.concertx.app.data.repository.TransactionRepository
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import com.concertx.app.util.Validators
import kotlinx.coroutines.launch

/**
 * ViewModel for concert details, real-time purchase validation, and atomic ticket checkout.
 */
class ConcertDetailViewModel(
    private val concertRepository: ConcertRepository,
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val concertIdLiveData = MutableLiveData<Int>()
    private val rawQuantityInput = MutableLiveData("")

    val concert: LiveData<ConcertEntity?> = concertIdLiveData.switchMap { concertId ->
        concertRepository.observeConcertById(concertId)
    }

    val isBuyEnabled: LiveData<Boolean> = MediatorLiveData<Boolean>().apply {
        value = false
        fun recalculate() {
            val currentConcert = concert.value
            val rawQty = rawQuantityInput.value.orEmpty()
            value = currentConcert != null &&
                Validators.isValidPurchaseInput(rawQty, currentConcert.stock)
        }
        addSource(concert) { recalculate() }
        addSource(rawQuantityInput) { recalculate() }
    }

    private val _purchaseResult = MutableLiveData<Event<AppResult<Unit>>>()
    val purchaseResult: LiveData<Event<AppResult<Unit>>> = _purchaseResult

    private var isPurchasing = false

    /** Starts observing [concertId] if it differs from the currently loaded concert ID. */
    fun loadConcert(concertId: Int) {
        if (concertIdLiveData.value != concertId) {
            concertIdLiveData.value = concertId
        }
    }

    /** Updates the current quantity input string to recalculate [isBuyEnabled]. */
    fun onQuantityChanged(rawQty: String) {
        if (rawQuantityInput.value != rawQty) {
            rawQuantityInput.value = rawQty
        }
    }

    /**
     * Purchases [rawQty] tickets for [concertId] under the logged-in user, or emits an error if logged out.
     */
    fun buyTicket(concertId: Int, rawQty: String) {
        val userId = authRepository.getLoggedInUserId()
        if (userId <= 0) {
            _purchaseResult.value = Event(AppResult.Error("Please log in to purchase tickets."))
            return
        }
        if (isPurchasing) return
        isPurchasing = true
        viewModelScope.launch {
            try {
                val result = transactionRepository.buyTicket(userId, concertId, rawQty)
                _purchaseResult.value = Event(result)
            } finally {
                isPurchasing = false
            }
        }
    }
}

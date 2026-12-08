package com.concertx.app.ui.transaction

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.TransactionRepository
import com.concertx.app.ui.common.Event
import com.concertx.app.util.AppResult
import kotlinx.coroutines.launch

/**
 * Outcome of updating a specific ticket transaction so the UI can target inline item errors.
 */
data class UpdateTransactionOutcome(
    val transactionId: Int,
    val result: AppResult<Unit>
)

/**
 * ViewModel managing the logged-in user's ticket transactions (list, quantity edit, cancellation).
 */
class TransactionViewModel(
    private val transactionRepository: TransactionRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    val transactions: LiveData<List<TransactionWithConcert>> = run {
        val userId = authRepository.getLoggedInUserId()
        if (userId <= 0) {
            MutableLiveData(emptyList())
        } else {
            transactionRepository.getUserTransactions(userId)
        }
    }

    private val _updateOutcome = MutableLiveData<Event<UpdateTransactionOutcome>>()
    val updateOutcome: LiveData<Event<UpdateTransactionOutcome>> = _updateOutcome

    private val _deleteResult = MutableLiveData<Event<AppResult<Unit>>>()
    val deleteResult: LiveData<Event<AppResult<Unit>>> = _deleteResult

    /**
     * Validates and updates [transactionId] to [rawNewQty], emitting [updateOutcome] for that item.
     */
    fun updateQuantity(transactionId: Int, rawNewQty: String) {
        viewModelScope.launch {
            val result = transactionRepository.updateTransactionQuantity(transactionId, rawNewQty)
            _updateOutcome.value = Event(UpdateTransactionOutcome(transactionId, result))
        }
    }

    /**
     * Deletes [transactionId] and restores its ticket quantity back to concert stock.
     */
    fun deleteTransaction(transactionId: Int) {
        viewModelScope.launch {
            val result = transactionRepository.deleteTransaction(transactionId)
            _deleteResult.value = Event(result)
        }
    }
}

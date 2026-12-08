package com.concertx.app.data.repository

import androidx.lifecycle.LiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.dao.TransactionDao
import com.concertx.app.data.local.entity.TransactionEntity
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.util.AppResult
import com.concertx.app.util.ValidationResult
import com.concertx.app.util.Validators
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository handling ticket purchases, quantity updates, and cancellations atomically with stock updates.
 */
class TransactionRepository(
    private val transactionDao: TransactionDao,
    private val concertDao: ConcertDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /** Observes all ticket purchases joined with concert metadata for [userId]. */
    fun getUserTransactions(userId: Int): LiveData<List<TransactionWithConcert>> =
        transactionDao.getTransactionsWithConcert(userId)

    /**
     * Atomically validates [rawQty] against current concert stock, inserts a purchase record,
     * and decrements the concert's remaining stock.
     */
    suspend fun buyTicket(
        userId: Int,
        concertId: Int,
        rawQty: String
    ): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            transactionRunner.runInTransaction {
                val concert = concertDao.getConcertById(concertId)
                    ?: return@runInTransaction AppResult.Error("Concert not found.")

                val validation = Validators.validatePurchaseQuantity(rawQty, concert.stock)
                if (validation is ValidationResult.Invalid) {
                    return@runInTransaction AppResult.Error(validation.message)
                }

                val qty = rawQty.trim().toInt()
                transactionDao.insertTransaction(
                    TransactionEntity(
                        userId = userId,
                        concertId = concertId,
                        quantity = qty
                    )
                )
                concertDao.updateStock(concertId, concert.stock - qty)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Failed to complete ticket purchase.", e)
        }
    }

    /**
     * Atomically validates [rawNewQty] against existing ticket quantity and remaining stock,
     * updates the transaction quantity, and adjusts concert stock by the delta.
     */
    suspend fun updateTransactionQuantity(
        transactionId: Int,
        rawNewQty: String
    ): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            transactionRunner.runInTransaction {
                val tx = transactionDao.getTransactionById(transactionId)
                    ?: return@runInTransaction AppResult.Error("Transaction not found.")
                val concert = concertDao.getConcertById(tx.concertId)
                    ?: return@runInTransaction AppResult.Error("Concert not found.")

                val validation = Validators.validateUpdateQuantity(rawNewQty, tx.quantity, concert.stock)
                if (validation is ValidationResult.Invalid) {
                    return@runInTransaction AppResult.Error(validation.message)
                }

                val newQty = rawNewQty.trim().toInt()
                val delta = newQty - tx.quantity
                transactionDao.updateQuantity(transactionId, newQty)
                concertDao.updateStock(tx.concertId, concert.stock - delta)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Failed to update ticket quantity.", e)
        }
    }

    /**
     * Atomically deletes [transactionId] and restores its purchased quantity back to concert stock.
     */
    suspend fun deleteTransaction(transactionId: Int): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            transactionRunner.runInTransaction {
                val tx = transactionDao.getTransactionById(transactionId)
                    ?: return@runInTransaction AppResult.Error("Transaction not found.")
                val concert = concertDao.getConcertById(tx.concertId)
                    ?: return@runInTransaction AppResult.Error("Concert not found.")

                transactionDao.deleteTransaction(transactionId)
                concertDao.updateStock(tx.concertId, concert.stock + tx.quantity)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Failed to cancel ticket.", e)
        }
    }
}

package com.concertx.app.data.repository

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.dao.TransactionDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.local.entity.TransactionEntity
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.util.AppResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionRepositoryTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Test
    fun buyTicket_validQuantity_insertsTransactionAndDecrementsStockAtomically() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 10)))
        val txDao = FakeTransactionDao(concertDao)
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        val result = repo.buyTicket(userId = 7, concertId = 1, rawQty = " 3 ")

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(1, runner.transactionCount)
        assertEquals(7, concertDao.getConcertById(1)?.stock)
        val saved = txDao.allTransactions()
        assertEquals(1, saved.size)
        assertEquals(TransactionEntity(transactionId = 1, userId = 7, concertId = 1, quantity = 3), saved[0])
    }

    @Test
    fun buyTicket_invalidOrMissingConcert_returnsErrorWithoutMutatingState() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 2), concert(id = 2, stock = 0)))
        val txDao = FakeTransactionDao(concertDao)
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        assertTrue(repo.buyTicket(userId = 7, concertId = 99, rawQty = "1") is AppResult.Error)
        assertTrue(repo.buyTicket(userId = 7, concertId = 1, rawQty = "0") is AppResult.Error)
        assertTrue(repo.buyTicket(userId = 7, concertId = 1, rawQty = "abc") is AppResult.Error)
        assertTrue(repo.buyTicket(userId = 7, concertId = 1, rawQty = "3") is AppResult.Error)
        assertTrue(repo.buyTicket(userId = 7, concertId = 2, rawQty = "1") is AppResult.Error)

        assertEquals(2, concertDao.getConcertById(1)?.stock)
        assertEquals(0, concertDao.getConcertById(2)?.stock)
        assertTrue(txDao.allTransactions().isEmpty())
    }

    @Test
    fun buyTicket_exceptionDuringStockUpdate_rollsBackTransactionAndReturnsError() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 10))).apply {
            onUpdateStockError = { IllegalStateException("SQLite write failure") }
        }
        val txDao = FakeTransactionDao(concertDao)
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        val result = repo.buyTicket(userId = 7, concertId = 1, rawQty = "4")

        assertTrue(result is AppResult.Error)
        assertEquals(1, runner.transactionCount)
        assertTrue(txDao.allTransactions().isEmpty())
        assertEquals(10, concertDao.getConcertById(1)?.stock)
    }

    @Test
    fun updateTransactionQuantity_increaseAndDecrease_adjustStockByDelta() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 5)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(TransactionEntity(transactionId = 10, userId = 7, concertId = 1, quantity = 2))
        )
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        val increaseResult = repo.updateTransactionQuantity(transactionId = 10, rawNewQty = "5")
        assertEquals(AppResult.Success(Unit), increaseResult)
        assertEquals(5, txDao.getTransactionById(10)?.quantity)
        assertEquals(2, concertDao.getConcertById(1)?.stock)

        val decreaseResult = repo.updateTransactionQuantity(transactionId = 10, rawNewQty = "1")
        assertEquals(AppResult.Success(Unit), decreaseResult)
        assertEquals(1, txDao.getTransactionById(10)?.quantity)
        assertEquals(6, concertDao.getConcertById(1)?.stock)
    }

    @Test
    fun updateTransactionQuantity_exceedingMaxOrMissingTx_returnsErrorWithoutMutating() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 3)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(TransactionEntity(transactionId = 10, userId = 7, concertId = 1, quantity = 2))
        )
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        assertTrue(repo.updateTransactionQuantity(transactionId = 999, rawNewQty = "1") is AppResult.Error)
        assertTrue(repo.updateTransactionQuantity(transactionId = 10, rawNewQty = "6") is AppResult.Error)
        assertTrue(repo.updateTransactionQuantity(transactionId = 10, rawNewQty = "0") is AppResult.Error)

        assertEquals(2, txDao.getTransactionById(10)?.quantity)
        assertEquals(3, concertDao.getConcertById(1)?.stock)
    }

    @Test
    fun deleteTransaction_existing_deletesRecordAndRestoresStockAtomically() = runTest {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 4)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(TransactionEntity(transactionId = 10, userId = 7, concertId = 1, quantity = 3))
        )
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        val result = repo.deleteTransaction(transactionId = 10)

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(1, runner.transactionCount)
        assertTrue(txDao.allTransactions().isEmpty())
        assertEquals(7, concertDao.getConcertById(1)?.stock)
        assertTrue(repo.deleteTransaction(transactionId = 10) is AppResult.Error)
    }

    @Test
    fun getUserTransactions_returnsJoinedTransactionsForUserNewestFirst() = runTest {
        val concertDao = FakeConcertDao(
            listOf(concert(id = 1, stock = 5), concert(id = 2, stock = 8))
        )
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(
                TransactionEntity(transactionId = 1, userId = 7, concertId = 1, quantity = 2),
                TransactionEntity(transactionId = 2, userId = 8, concertId = 2, quantity = 1),
                TransactionEntity(transactionId = 3, userId = 7, concertId = 2, quantity = 4)
            )
        )
        val runner = FakeTransactionRunner(concertDao, txDao)
        val repo = TransactionRepository(txDao, concertDao, runner, StandardTestDispatcher(testScheduler))

        val user7Tx = repo.getUserTransactions(7).value
        assertEquals(2, user7Tx?.size)
        assertEquals(listOf(3, 1), user7Tx?.map { it.transactionId })
        assertEquals("Title 2", user7Tx?.first()?.title)
        assertEquals(8, user7Tx?.first()?.currentStock)
    }

    private fun concert(id: Int, stock: Int) = ConcertEntity(
        concertId = id,
        title = "Title $id",
        artist = "Artist $id",
        venue = "Venue $id",
        city = "Jakarta",
        latitude = -6.2,
        longitude = 106.8,
        date = "2026-12-01",
        price = 250_000,
        image = "niki",
        description = "Desc $id",
        stock = stock
    )

    private class FakeTransactionRunner(
        private val concertDao: FakeConcertDao,
        private val txDao: FakeTransactionDao
    ) : DatabaseTransactionRunner {
        var transactionCount = 0

        override suspend fun <R> runInTransaction(block: suspend () -> R): R {
            transactionCount++
            val concertSnapshot = concertDao.snapshot()
            val txSnapshot = txDao.snapshot()
            return try {
                block()
            } catch (t: Throwable) {
                concertDao.restore(concertSnapshot)
                txDao.restore(txSnapshot)
                throw t
            }
        }
    }

    private class FakeConcertDao(initial: List<ConcertEntity> = emptyList()) : ConcertDao {
        private val items = initial.toMutableList()
        var onUpdateStockError: (() -> Throwable)? = null

        fun snapshot(): List<ConcertEntity> = items.toList()

        fun restore(snapshot: List<ConcertEntity>) {
            items.clear()
            items.addAll(snapshot)
        }

        override suspend fun insertAll(concerts: List<ConcertEntity>) {
            items.addAll(concerts)
        }

        override suspend fun getConcertCount(): Int = items.size

        override fun getAllConcerts(): LiveData<List<ConcertEntity>> = MutableLiveData(items.toList())

        override suspend fun getConcertById(concertId: Int): ConcertEntity? =
            items.find { it.concertId == concertId }

        override fun observeConcertById(concertId: Int): LiveData<ConcertEntity?> =
            MutableLiveData(items.find { it.concertId == concertId })

        override suspend fun updateStock(concertId: Int, newStock: Int) {
            onUpdateStockError?.invoke()?.let { throw it }
            val idx = items.indexOfFirst { it.concertId == concertId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(stock = newStock)
            }
        }

        override fun searchConcerts(query: String): LiveData<List<ConcertEntity>> =
            MutableLiveData(emptyList())
    }

    private class FakeTransactionDao(
        private val concertDao: FakeConcertDao,
        initial: List<TransactionEntity> = emptyList()
    ) : TransactionDao {
        private val items = initial.toMutableList()
        private var nextId = (items.maxOfOrNull { it.transactionId } ?: 0) + 1

        fun allTransactions(): List<TransactionEntity> = items.toList()

        fun snapshot(): Pair<List<TransactionEntity>, Int> = items.toList() to nextId

        fun restore(snapshot: Pair<List<TransactionEntity>, Int>) {
            items.clear()
            items.addAll(snapshot.first)
            nextId = snapshot.second
        }

        override suspend fun insertTransaction(transaction: TransactionEntity): Long {
            val id = if (transaction.transactionId == 0) nextId++ else transaction.transactionId
            items.add(transaction.copy(transactionId = id))
            return id.toLong()
        }

        override fun getTransactionsWithConcert(userId: Int): LiveData<List<TransactionWithConcert>> {
            val joined = items
                .filter { it.userId == userId }
                .sortedByDescending { it.transactionId }
                .mapNotNull { tx ->
                    val c = concertDao.snapshot().find { it.concertId == tx.concertId } ?: return@mapNotNull null
                    TransactionWithConcert(
                        transactionId = tx.transactionId,
                        userId = tx.userId,
                        concertId = tx.concertId,
                        quantity = tx.quantity,
                        title = c.title,
                        venue = c.venue,
                        date = c.date,
                        image = c.image,
                        price = c.price,
                        currentStock = c.stock
                    )
                }
            return MutableLiveData(joined)
        }

        override suspend fun getTransactionById(transactionId: Int): TransactionEntity? =
            items.find { it.transactionId == transactionId }

        override suspend fun updateQuantity(transactionId: Int, newQuantity: Int) {
            val idx = items.indexOfFirst { it.transactionId == transactionId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(quantity = newQuantity)
            }
        }

        override suspend fun deleteTransaction(transactionId: Int) {
            items.removeAll { it.transactionId == transactionId }
        }
    }
}

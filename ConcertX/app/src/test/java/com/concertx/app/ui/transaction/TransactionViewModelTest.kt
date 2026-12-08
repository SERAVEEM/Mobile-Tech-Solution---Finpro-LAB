package com.concertx.app.ui.transaction

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.dao.TransactionDao
import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.local.entity.TransactionEntity
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.data.otp.OtpDispatcher
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.DatabaseTransactionRunner
import com.concertx.app.data.repository.TransactionRepository
import com.concertx.app.data.session.SessionManager
import com.concertx.app.data.session.UserSessionStore
import com.concertx.app.util.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun transactions_whenLoggedOut_returnsEmptyList() {
        val viewModel = createViewModel(loggedInUserId = null)

        assertEquals(emptyList<TransactionWithConcert>(), viewModel.transactions.value)
    }

    @Test
    fun transactions_whenLoggedIn_observesOnlyLoggedInUsersTransactions() {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 10)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(
                TransactionEntity(transactionId = 1, userId = 7, concertId = 1, quantity = 2),
                TransactionEntity(transactionId = 2, userId = 99, concertId = 1, quantity = 3)
            )
        )
        val viewModel = createViewModel(concertDao, txDao, loggedInUserId = 7)

        val list = viewModel.transactions.value
        assertEquals(1, list?.size)
        assertEquals(1, list?.first()?.transactionId)
        assertEquals(2, list?.first()?.quantity)
    }

    @Test
    fun updateQuantity_validAndInvalid_emitsTargetedOutcomeAndAdjustsStock() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 5)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(TransactionEntity(transactionId = 10, userId = 7, concertId = 1, quantity = 2))
        )
        val viewModel = createViewModel(concertDao, txDao, loggedInUserId = 7)

        viewModel.updateQuantity(10, "4")
        advanceUntilIdle()

        val successOutcome = viewModel.updateOutcome.value?.getContentIfNotHandled()
        assertEquals(UpdateTransactionOutcome(10, AppResult.Success(Unit)), successOutcome)
        assertEquals(4, viewModel.transactions.value?.first()?.quantity)
        assertEquals(3, concertDao.getConcertById(1)?.stock)

        // Exceeds max allowed (4 + 3 = 7)
        viewModel.updateQuantity(10, "8")
        advanceUntilIdle()

        val errorOutcome = viewModel.updateOutcome.value?.getContentIfNotHandled()
        assertEquals(10, errorOutcome?.transactionId)
        assertTrue(errorOutcome?.result is AppResult.Error)
        assertEquals(4, viewModel.transactions.value?.first()?.quantity)
        assertEquals(3, concertDao.getConcertById(1)?.stock)
    }

    @Test
    fun deleteTransaction_existingAndMissing_emitsResultAndRestoresStock() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 4)))
        val txDao = FakeTransactionDao(
            concertDao,
            listOf(TransactionEntity(transactionId = 10, userId = 7, concertId = 1, quantity = 3))
        )
        val viewModel = createViewModel(concertDao, txDao, loggedInUserId = 7)

        viewModel.deleteTransaction(10)
        advanceUntilIdle()

        assertEquals(AppResult.Success(Unit), viewModel.deleteResult.value?.getContentIfNotHandled())
        assertTrue(viewModel.transactions.value.orEmpty().isEmpty())
        assertEquals(7, concertDao.getConcertById(1)?.stock)

        viewModel.deleteTransaction(999)
        advanceUntilIdle()

        assertTrue(viewModel.deleteResult.value?.getContentIfNotHandled() is AppResult.Error)
    }

    private fun createViewModel(
        concertDao: FakeConcertDao = FakeConcertDao(),
        txDao: FakeTransactionDao = FakeTransactionDao(concertDao),
        loggedInUserId: Int? = 7
    ): TransactionViewModel {
        val sessionStore = FakeSessionStore().apply {
            if (loggedInUserId != null) saveSession(loggedInUserId, "axel")
        }
        val authRepo = AuthRepository(
            userDao = FakeUserDao(),
            sessionStore = sessionStore,
            otpManager = OtpManager(),
            otpDispatcher = FakeOtpDispatcher(),
            ioDispatcher = testDispatcher
        )
        val txRepo = TransactionRepository(
            transactionDao = txDao,
            concertDao = concertDao,
            transactionRunner = FakeTransactionRunner(),
            ioDispatcher = testDispatcher
        )
        return TransactionViewModel(txRepo, authRepo)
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
        price = 300_000,
        image = "tulus",
        description = "Desc $id",
        stock = stock
    )

    private class FakeTransactionRunner : DatabaseTransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
    }

    private class FakeConcertDao(initial: List<ConcertEntity> = emptyList()) : ConcertDao {
        private val items = initial.toMutableList()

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
            val idx = items.indexOfFirst { it.concertId == concertId }
            if (idx >= 0) items[idx] = items[idx].copy(stock = newStock)
        }

        override fun searchConcerts(query: String): LiveData<List<ConcertEntity>> =
            MutableLiveData(emptyList())
    }

    private class FakeTransactionDao(
        private val concertDao: FakeConcertDao,
        initial: List<TransactionEntity> = emptyList()
    ) : TransactionDao {
        private val items = initial.toMutableList()
        private val observers = mutableMapOf<Int, MutableLiveData<List<TransactionWithConcert>>>()
        private var nextId = (items.maxOfOrNull { it.transactionId } ?: 0) + 1

        override suspend fun insertTransaction(transaction: TransactionEntity): Long {
            val id = nextId++
            items.add(transaction.copy(transactionId = id))
            refresh(transaction.userId)
            return id.toLong()
        }

        override fun getTransactionsWithConcert(userId: Int): LiveData<List<TransactionWithConcert>> =
            observers.getOrPut(userId) { MutableLiveData(buildList(userId)) }

        override suspend fun getTransactionById(transactionId: Int): TransactionEntity? =
            items.find { it.transactionId == transactionId }

        override suspend fun updateQuantity(transactionId: Int, newQuantity: Int) {
            val idx = items.indexOfFirst { it.transactionId == transactionId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(quantity = newQuantity)
                refresh(items[idx].userId)
            }
        }

        override suspend fun deleteTransaction(transactionId: Int) {
            val affectedUsers = items.filter { it.transactionId == transactionId }.map { it.userId }.distinct()
            items.removeAll { it.transactionId == transactionId }
            affectedUsers.forEach(::refresh)
        }

        private fun refresh(userId: Int) {
            observers[userId]?.value = buildList(userId)
        }

        private fun buildList(userId: Int): List<TransactionWithConcert> =
            items.filter { it.userId == userId }
                .sortedByDescending { it.transactionId }
                .mapNotNull { tx ->
                    val c = concertDao.getAllConcerts().value?.find { it.concertId == tx.concertId }
                        ?: return@mapNotNull null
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
    }

    private class FakeUserDao : UserDao {
        override suspend fun insertUser(user: UserEntity): Long = 1L
        override suspend fun getUserByUsername(username: String): UserEntity? = null
        override suspend fun getUserById(userId: Int): UserEntity? = null
    }

    private class FakeSessionStore : UserSessionStore {
        private var userId = SessionManager.NO_USER_ID
        private var username: String? = null

        override fun saveSession(userId: Int, username: String) {
            this.userId = userId
            this.username = username
        }

        override fun getLoggedInUserId(): Int = userId
        override fun getLoggedInUsername(): String? = username
        override fun isLoggedIn(): Boolean = userId != SessionManager.NO_USER_ID && !username.isNullOrBlank()
        override fun clearSession() {
            userId = SessionManager.NO_USER_ID
            username = null
        }
    }

    private class FakeOtpDispatcher : OtpDispatcher {
        override fun sendOtp(phoneNumber: String, otpCode: String): SmsDispatchResult =
            SmsDispatchResult(false, otpCode, "Debug")
    }
}

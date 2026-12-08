package com.concertx.app.ui.detail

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
import com.concertx.app.data.remote.ConcertRemoteDataSource
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.ConcertRepository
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConcertDetailViewModelTest {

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
    fun isBuyEnabled_combinesConcertStockAndQuantityInput() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 5), concert(id = 2, stock = 0)))
        val viewModel = createViewModel(concertDao = concertDao)
        viewModel.concert.observeForever { }
        viewModel.isBuyEnabled.observeForever { }

        assertEquals(false, viewModel.isBuyEnabled.value)

        viewModel.loadConcert(1)
        assertEquals(1, viewModel.concert.value?.concertId)
        assertEquals(false, viewModel.isBuyEnabled.value)

        viewModel.onQuantityChanged("3")
        assertEquals(true, viewModel.isBuyEnabled.value)

        viewModel.onQuantityChanged("0")
        assertEquals(false, viewModel.isBuyEnabled.value)

        viewModel.onQuantityChanged("6")
        assertEquals(false, viewModel.isBuyEnabled.value)

        viewModel.onQuantityChanged("abc")
        assertEquals(false, viewModel.isBuyEnabled.value)

        viewModel.onQuantityChanged("2")
        assertEquals(true, viewModel.isBuyEnabled.value)

        // Stock drop below entered quantity immediately disables Buy
        concertDao.updateStock(1, 1)
        assertEquals(false, viewModel.isBuyEnabled.value)

        // Sold-out concert keeps Buy disabled even for qty 1
        viewModel.loadConcert(2)
        viewModel.onQuantityChanged("1")
        assertEquals(false, viewModel.isBuyEnabled.value)
    }

    @Test
    fun buyTicket_whenLoggedOut_emitsErrorWithoutChangingStock() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 5)))
        val txDao = FakeTransactionDao()
        val viewModel = createViewModel(concertDao = concertDao, txDao = txDao, loggedInUserId = null)

        viewModel.buyTicket(1, "2")
        advanceUntilIdle()

        val result = viewModel.purchaseResult.value?.getContentIfNotHandled()
        assertTrue(result is AppResult.Error)
        assertEquals(5, concertDao.getConcertById(1)?.stock)
        assertTrue(txDao.allTransactions().isEmpty())
    }

    @Test
    fun buyTicket_whenLoggedInAndValid_persistsTransactionAndUpdatesConcertStock() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao(listOf(concert(id = 1, stock = 5)))
        val txDao = FakeTransactionDao()
        val viewModel = createViewModel(concertDao = concertDao, txDao = txDao, loggedInUserId = 7)
        viewModel.concert.observeForever { }
        viewModel.isBuyEnabled.observeForever { }

        viewModel.loadConcert(1)
        viewModel.onQuantityChanged("2")
        assertTrue(viewModel.isBuyEnabled.value == true)

        viewModel.buyTicket(1, "2")
        advanceUntilIdle()

        val result = viewModel.purchaseResult.value?.getContentIfNotHandled()
        assertEquals(AppResult.Success(Unit), result)
        assertEquals(3, viewModel.concert.value?.stock)
        assertEquals(1, txDao.allTransactions().size)
        assertEquals(7, txDao.allTransactions().first().userId)
        assertEquals(2, txDao.allTransactions().first().quantity)

        // Quantity "4" would now exceed remaining stock 3
        viewModel.onQuantityChanged("4")
        assertFalse(viewModel.isBuyEnabled.value == true)
    }

    private fun createViewModel(
        concertDao: FakeConcertDao = FakeConcertDao(),
        txDao: FakeTransactionDao = FakeTransactionDao(),
        loggedInUserId: Int? = 7
    ): ConcertDetailViewModel {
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
        val concertRepo = ConcertRepository(
            concertDao = concertDao,
            remoteDataSource = object : ConcertRemoteDataSource {
                override suspend fun fetchConcerts(): List<ConcertEntity> = emptyList()
            },
            ioDispatcher = testDispatcher
        )
        val txRepo = TransactionRepository(
            transactionDao = txDao,
            concertDao = concertDao,
            transactionRunner = FakeTransactionRunner(),
            ioDispatcher = testDispatcher
        )
        return ConcertDetailViewModel(concertRepo, txRepo, authRepo)
    }

    private fun concert(id: Int, stock: Int) = ConcertEntity(
        concertId = id,
        title = "Concert $id",
        artist = "Artist $id",
        venue = "Venue $id",
        city = "Jakarta",
        latitude = -6.2,
        longitude = 106.8,
        date = "2026-12-01",
        price = 500_000,
        image = "lany",
        description = "Description $id",
        stock = stock
    )

    private class FakeTransactionRunner : DatabaseTransactionRunner {
        override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
    }

    private class FakeConcertDao(initial: List<ConcertEntity> = emptyList()) : ConcertDao {
        private val items = initial.toMutableList()
        private val observers = mutableMapOf<Int, MutableLiveData<ConcertEntity?>>()

        override suspend fun insertAll(concerts: List<ConcertEntity>) {
            items.addAll(concerts)
        }

        override suspend fun getConcertCount(): Int = items.size

        override fun getAllConcerts(): LiveData<List<ConcertEntity>> = MutableLiveData(items.toList())

        override suspend fun getConcertById(concertId: Int): ConcertEntity? =
            items.find { it.concertId == concertId }

        override fun observeConcertById(concertId: Int): LiveData<ConcertEntity?> =
            observers.getOrPut(concertId) {
                MutableLiveData(items.find { it.concertId == concertId })
            }

        override suspend fun updateStock(concertId: Int, newStock: Int) {
            val idx = items.indexOfFirst { it.concertId == concertId }
            if (idx >= 0) {
                val updated = items[idx].copy(stock = newStock)
                items[idx] = updated
                observers[concertId]?.value = updated
            }
        }

        override fun searchConcerts(query: String): LiveData<List<ConcertEntity>> =
            MutableLiveData(emptyList())
    }

    private class FakeTransactionDao : TransactionDao {
        private val items = mutableListOf<TransactionEntity>()
        private var nextId = 1

        fun allTransactions(): List<TransactionEntity> = items.toList()

        override suspend fun insertTransaction(transaction: TransactionEntity): Long {
            val id = nextId++
            items.add(transaction.copy(transactionId = id))
            return id.toLong()
        }

        override fun getTransactionsWithConcert(userId: Int): LiveData<List<TransactionWithConcert>> =
            MutableLiveData(emptyList())

        override suspend fun getTransactionById(transactionId: Int): TransactionEntity? =
            items.find { it.transactionId == transactionId }

        override suspend fun updateQuantity(transactionId: Int, newQuantity: Int) = Unit
        override suspend fun deleteTransaction(transactionId: Int) = Unit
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

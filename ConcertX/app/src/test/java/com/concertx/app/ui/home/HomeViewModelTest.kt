package com.concertx.app.ui.home

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.otp.OtpDispatcher
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.remote.ConcertRemoteDataSource
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.ConcertRepository
import com.concertx.app.data.session.SessionManager
import com.concertx.app.data.session.UserSessionStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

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
    fun syncConcertsIfNeeded_whenCatalogEmpty_fetchesRemoteAndTogglesLoading() = runTest(testDispatcher) {
        val remoteConcerts = listOf(
            concert(id = 1, city = "Jakarta"),
            concert(id = 2, city = "Surabaya")
        )
        val concertDao = FakeConcertDao()
        val remoteDataSource = FakeRemoteDataSource { remoteConcerts }
        val viewModel = HomeViewModel(
            concertRepository = ConcertRepository(concertDao, remoteDataSource, testDispatcher)
        )
        val loadingStates = mutableListOf<Boolean>()
        viewModel.isLoading.observeForever { loadingStates.add(it) }
        viewModel.concerts.observeForever { }

        viewModel.syncConcertsIfNeeded()
        assertEquals(true, viewModel.isLoading.value)

        advanceUntilIdle()

        assertEquals(listOf(false, true, false), loadingStates)
        assertEquals(1, remoteDataSource.fetchCount)
        assertEquals(remoteConcerts, viewModel.concerts.value)
    }

    @Test
    fun syncConcertsIfNeeded_whenCatalogAlreadyPopulated_skipsRemoteFetch() = runTest(testDispatcher) {
        val cached = listOf(concert(id = 1, city = "Jakarta"))
        val concertDao = FakeConcertDao(cached)
        val remoteDataSource = FakeRemoteDataSource { error("Should not fetch remote") }
        val viewModel = HomeViewModel(
            concertRepository = ConcertRepository(concertDao, remoteDataSource, testDispatcher)
        )
        viewModel.concerts.observeForever { }

        viewModel.syncConcertsIfNeeded()
        advanceUntilIdle()

        assertEquals(0, remoteDataSource.fetchCount)
        assertEquals(false, viewModel.isLoading.value)
        assertEquals(cached, viewModel.concerts.value)
        assertNull(viewModel.errorMessage.value)
    }

    @Test
    fun syncConcertsIfNeeded_whenRemoteFails_emitsErrorAndResetsLoading() = runTest(testDispatcher) {
        val concertDao = FakeConcertDao()
        val remoteDataSource = FakeRemoteDataSource { throw IllegalStateException("Network unavailable") }
        val viewModel = HomeViewModel(
            concertRepository = ConcertRepository(concertDao, remoteDataSource, testDispatcher)
        )

        viewModel.syncConcertsIfNeeded()
        advanceUntilIdle()

        assertEquals(false, viewModel.isLoading.value)
        assertEquals("Network unavailable", viewModel.errorMessage.value?.getContentIfNotHandled())
    }

    @Test
    fun syncConcertsIfNeeded_concurrentCallWhileLoading_isIgnored() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val concertDao = FakeConcertDao()
        val remoteDataSource = FakeRemoteDataSource {
            gate.await()
            listOf(concert(id = 1, city = "Jakarta"))
        }
        val viewModel = HomeViewModel(
            concertRepository = ConcertRepository(concertDao, remoteDataSource, testDispatcher)
        )

        viewModel.syncConcertsIfNeeded()
        runCurrent()
        assertEquals(true, viewModel.isLoading.value)

        viewModel.syncConcertsIfNeeded()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, remoteDataSource.fetchCount)
        assertEquals(false, viewModel.isLoading.value)
    }

    @Test
    fun selectCity_filtersConcertsCaseInsensitivelyAndResetsWhenNullOrBlank() {
        val jakarta = concert(id = 1, city = "Jakarta")
        val jogjakarta = concert(id = 2, city = "Jogjakarta")
        val surabaya = concert(id = 3, city = "Surabaya")
        val concertDao = FakeConcertDao(listOf(jakarta, jogjakarta, surabaya))
        val viewModel = HomeViewModel(
            concertRepository = ConcertRepository(
                concertDao = concertDao,
                remoteDataSource = FakeRemoteDataSource { emptyList() },
                ioDispatcher = testDispatcher
            )
        )
        viewModel.concerts.observeForever { }

        assertNull(viewModel.selectedCity.value)
        assertEquals(listOf(jakarta, jogjakarta, surabaya), viewModel.concerts.value)

        viewModel.selectCity("jakarta")
        assertEquals("jakarta", viewModel.selectedCity.value)
        assertEquals(listOf(jakarta), viewModel.concerts.value)

        viewModel.selectCity("Surabaya")
        assertEquals(listOf(surabaya), viewModel.concerts.value)

        viewModel.selectCity("Bandung")
        assertTrue(viewModel.concerts.value.orEmpty().isEmpty())

        viewModel.selectCity("   ")
        assertEquals(listOf(jakarta, jogjakarta, surabaya), viewModel.concerts.value)

        viewModel.selectCity("Jogjakarta")
        assertEquals(listOf(jogjakarta), viewModel.concerts.value)

        viewModel.selectCity(null)
        assertNull(viewModel.selectedCity.value)
        assertEquals(listOf(jakarta, jogjakarta, surabaya), viewModel.concerts.value)
    }

    @Test
    fun loadGreeting_reflectsLoggedInUserOrNullSession() = runTest(testDispatcher) {
        val userDao = FakeUserDao(
            listOf(
                UserEntity(
                    userId = 7,
                    email = "axel@example.com",
                    username = "axel",
                    phoneNumber = "081234567890",
                    password = "hash"
                )
            )
        )
        val sessionStore = FakeSessionStore().apply { saveSession(7, "axel") }
        val authRepo = AuthRepository(
            userDao = userDao,
            sessionStore = sessionStore,
            otpManager = OtpManager(),
            otpDispatcher = FakeOtpDispatcher(),
            ioDispatcher = testDispatcher
        )
        val concertRepo = ConcertRepository(
            concertDao = FakeConcertDao(),
            remoteDataSource = FakeRemoteDataSource { emptyList() },
            ioDispatcher = testDispatcher
        )
        val viewModel = HomeViewModel(concertRepo, authRepo)

        viewModel.loadGreeting()
        advanceUntilIdle()
        assertEquals("axel", viewModel.greetingUsername.value)

        sessionStore.clearSession()
        viewModel.loadGreeting()
        advanceUntilIdle()
        assertNull(viewModel.greetingUsername.value)

        val viewModelWithoutAuth = HomeViewModel(concertRepo)
        viewModelWithoutAuth.loadGreeting()
        advanceUntilIdle()
        assertNull(viewModelWithoutAuth.greetingUsername.value)
    }

    private fun concert(id: Int, city: String) = ConcertEntity(
        concertId = id,
        title = "Concert $id",
        artist = "Artist $id",
        venue = "Venue $id",
        city = city,
        latitude = -6.2,
        longitude = 106.8,
        date = "2026-10-09",
        price = 500_000,
        image = "lany",
        description = "Description $id",
        stock = 50
    )

    private class FakeRemoteDataSource(
        private val onFetch: suspend () -> List<ConcertEntity>
    ) : ConcertRemoteDataSource {
        var fetchCount = 0

        override suspend fun fetchConcerts(): List<ConcertEntity> {
            fetchCount++
            return onFetch()
        }
    }

    private class FakeConcertDao(initial: List<ConcertEntity> = emptyList()) : ConcertDao {
        private val items = initial.toMutableList()
        private val allConcertsLiveData = MutableLiveData(items.toList())

        override suspend fun insertAll(concerts: List<ConcertEntity>) {
            items.addAll(concerts)
            allConcertsLiveData.value = items.toList()
        }

        override suspend fun getConcertCount(): Int = items.size

        override fun getAllConcerts(): LiveData<List<ConcertEntity>> = allConcertsLiveData

        override suspend fun getConcertById(concertId: Int): ConcertEntity? =
            items.find { it.concertId == concertId }

        override fun observeConcertById(concertId: Int): LiveData<ConcertEntity?> =
            MutableLiveData(items.find { it.concertId == concertId })

        override suspend fun updateStock(concertId: Int, newStock: Int) = Unit

        override fun searchConcerts(query: String): LiveData<List<ConcertEntity>> =
            MutableLiveData(emptyList())
    }

    private class FakeUserDao(initial: List<UserEntity> = emptyList()) : UserDao {
        private val users = initial.toMutableList()

        override suspend fun insertUser(user: UserEntity): Long = 1L
        override suspend fun getUserByUsername(username: String): UserEntity? =
            users.find { it.username == username }

        override suspend fun getUserById(userId: Int): UserEntity? =
            users.find { it.userId == userId }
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

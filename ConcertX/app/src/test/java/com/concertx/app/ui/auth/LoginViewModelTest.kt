package com.concertx.app.ui.auth

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.otp.OtpDispatcher
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.session.SessionManager
import com.concertx.app.data.session.UserSessionStore
import com.concertx.app.util.AppResult
import com.concertx.app.util.PasswordHasher
import java.security.SecureRandom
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {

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
    fun isLoggedIn_reflectsSessionStoreState() {
        val sessionStore = FakeSessionStore()
        val viewModel = LoginViewModel(createRepository(sessionStore = sessionStore))

        assertFalse(viewModel.isLoggedIn())

        sessionStore.saveSession(1, "axel")
        assertTrue(viewModel.isLoggedIn())
    }

    @Test
    fun login_validCredentials_togglesLoadingAndEmitsOneShotChallenge() = runTest(testDispatcher) {
        val userDao = FakeUserDao(
            listOf(
                UserEntity(
                    userId = 1,
                    email = "axel@example.com",
                    username = "axel",
                    phoneNumber = "081234567890",
                    password = PasswordHasher.hash("secret123")
                )
            )
        )
        val viewModel = LoginViewModel(createRepository(userDao = userDao))
        val loadingStates = mutableListOf<Boolean>()
        viewModel.isLoading.observeForever { loadingStates.add(it) }

        viewModel.login("axel", "secret123")
        assertEquals(true, viewModel.isLoading.value)

        advanceUntilIdle()

        assertEquals(listOf(false, true, false), loadingStates)
        val event = viewModel.loginResult.value!!
        val result = event.getContentIfNotHandled()
        assertTrue(result is AppResult.Success)
        val challenge = (result as AppResult.Success).data
        assertEquals(1, challenge.userId)
        assertEquals("081234567890", challenge.phoneNumber)
        assertEquals("000042", challenge.dispatchResult.debugOtpCode)
        assertNull(event.getContentIfNotHandled())
        assertEquals(result, event.peekContent())
    }

    @Test
    fun login_invalidCredentials_emitsErrorAndResetsLoading() = runTest(testDispatcher) {
        val userDao = FakeUserDao(
            listOf(
                UserEntity(
                    userId = 1,
                    email = "axel@example.com",
                    username = "axel",
                    phoneNumber = "081234567890",
                    password = PasswordHasher.hash("secret123")
                )
            )
        )
        val viewModel = LoginViewModel(createRepository(userDao = userDao))

        viewModel.login("axel", "wrongpass")
        advanceUntilIdle()

        assertEquals(false, viewModel.isLoading.value)
        val result = viewModel.loginResult.value?.getContentIfNotHandled()
        assertTrue(result is AppResult.Error)
        assertEquals("Invalid username or password.", (result as AppResult.Error).message)
    }

    @Test
    fun login_concurrentCallWhileLoading_isIgnored() = runTest(testDispatcher) {
        val gate = CompletableDeferred<Unit>()
        val userDao = FakeUserDao(
            listOf(
                UserEntity(
                    userId = 1,
                    email = "axel@example.com",
                    username = "axel",
                    phoneNumber = "081234567890",
                    password = PasswordHasher.hash("secret123")
                )
            ),
            lookupGate = gate
        )
        val viewModel = LoginViewModel(createRepository(userDao = userDao))

        viewModel.login("axel", "secret123")
        runCurrent()
        assertEquals(true, viewModel.isLoading.value)

        // Second call while still loading must be ignored
        viewModel.login("axel", "secret123")
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, userDao.lookupCount)
        assertEquals(false, viewModel.isLoading.value)
        assertTrue(viewModel.loginResult.value?.getContentIfNotHandled() is AppResult.Success)
    }

    private fun createRepository(
        userDao: FakeUserDao = FakeUserDao(),
        sessionStore: FakeSessionStore = FakeSessionStore()
    ): AuthRepository {
        val otpManager = OtpManager(
            clock = { 1_000_000L + testDispatcher.scheduler.currentTime },
            random = object : SecureRandom() {
                override fun nextInt(bound: Int): Int = 42
            }
        )
        return AuthRepository(
            userDao = userDao,
            sessionStore = sessionStore,
            otpManager = otpManager,
            otpDispatcher = FakeOtpDispatcher(),
            ioDispatcher = testDispatcher
        )
    }

    private class FakeUserDao(
        initial: List<UserEntity> = emptyList(),
        private val lookupGate: CompletableDeferred<Unit>? = null
    ) : UserDao {
        private val users = initial.toMutableList()
        var lookupCount = 0

        override suspend fun insertUser(user: UserEntity): Long {
            users.add(user)
            return user.userId.toLong()
        }

        override suspend fun getUserByUsername(username: String): UserEntity? {
            lookupCount++
            lookupGate?.await()
            return users.find { it.username == username }
        }

        override suspend fun getUserById(userId: Int): UserEntity? =
            users.find { it.userId == userId }
    }

    private class FakeSessionStore : UserSessionStore {
        private var userId: Int = SessionManager.NO_USER_ID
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
            SmsDispatchResult(
                sentViaSmsManager = false,
                debugOtpCode = otpCode,
                statusMessage = "Debug OTP: $otpCode"
            )
    }
}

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class OtpViewModelTest {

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
    fun startCooldownTicker_countsDownAndCancelsPreviousTicker() = runTest(testDispatcher) {
        val repo = createSignedInChallengeRepo()
        val viewModel = OtpViewModel(repo)

        assertEquals("081234567890", viewModel.getPendingPhoneNumber())
        assertEquals(30, viewModel.cooldownSeconds.value)
        assertEquals(OtpManager.MAX_RESEND_ATTEMPTS, viewModel.remainingResendAttempts.value)

        viewModel.startCooldownTicker()
        runCurrent()
        assertEquals(30, viewModel.cooldownSeconds.value)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(29, viewModel.cooldownSeconds.value)

        // Restarting ticker cancels prior job so ticks remain 1s at a time
        viewModel.startCooldownTicker()
        runCurrent()
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(28, viewModel.cooldownSeconds.value)

        advanceUntilIdle()
        assertEquals(0, viewModel.cooldownSeconds.value)
    }

    @Test
    fun startCooldownTicker_withFixedClock_terminatesSafelyOnAdvanceUntilIdle() = runTest(testDispatcher) {
        val repo = createSignedInChallengeRepo(clock = { 1_000_000L })
        val viewModel = OtpViewModel(repo)

        viewModel.startCooldownTicker()
        advanceUntilIdle()

        assertEquals(0, viewModel.cooldownSeconds.value)
    }

    @Test
    fun resendOtp_respectsCooldownAndRestartsTickerOnSuccess() = runTest(testDispatcher) {
        val repo = createSignedInChallengeRepo()
        val viewModel = OtpViewModel(repo)

        viewModel.resendOtp()
        val earlyResult = viewModel.resendResult.value?.getContentIfNotHandled()
        assertTrue(earlyResult is AppResult.Error)
        assertEquals(OtpManager.MAX_RESEND_ATTEMPTS, viewModel.remainingResendAttempts.value)

        viewModel.startCooldownTicker()
        advanceTimeBy(OtpManager.RESEND_COOLDOWN_MILLIS)
        runCurrent()
        assertEquals(0, viewModel.cooldownSeconds.value)

        viewModel.resendOtp()
        val resendSuccess = viewModel.resendResult.value?.getContentIfNotHandled()
        assertTrue(resendSuccess is AppResult.Success)
        assertEquals("000101", (resendSuccess as AppResult.Success).data.debugOtpCode)
        assertEquals(2, viewModel.remainingResendAttempts.value)
        assertEquals(30, viewModel.cooldownSeconds.value)

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(29, viewModel.cooldownSeconds.value)

        advanceUntilIdle()
    }

    @Test
    fun verifyOtp_invalidKeepsTickerAndValidPersistsSessionAndCancelsTicker() = runTest(testDispatcher) {
        val repo = createSignedInChallengeRepo()
        val viewModel = OtpViewModel(repo)

        viewModel.startCooldownTicker()
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(28, viewModel.cooldownSeconds.value)

        viewModel.verifyOtp("999999")
        runCurrent()
        val invalidResult = viewModel.verifyResult.value?.getContentIfNotHandled()
        assertTrue(invalidResult is AppResult.Error)
        assertFalse(repo.isLoggedIn())

        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(27, viewModel.cooldownSeconds.value)

        viewModel.verifyOtp("000100")
        advanceUntilIdle()

        val validResult = viewModel.verifyResult.value?.getContentIfNotHandled()
        assertTrue(validResult is AppResult.Success)
        assertEquals("axel", (validResult as AppResult.Success).data.username)
        assertTrue(repo.isLoggedIn())
        assertEquals(0, viewModel.cooldownSeconds.value)
        assertEquals(0, viewModel.remainingResendAttempts.value)
        assertNull(viewModel.getPendingPhoneNumber())
    }

    private suspend fun createSignedInChallengeRepo(
        clock: () -> Long = { 1_000_000L + testDispatcher.scheduler.currentTime }
    ): AuthRepository {
        var nextOtp = 100
        val otpManager = OtpManager(
            clock = clock,
            random = object : SecureRandom() {
                override fun nextInt(bound: Int): Int = nextOtp++
            }
        )
        val userDao = FakeUserDao(
            listOf(
                UserEntity(
                    userId = 7,
                    email = "axel@example.com",
                    username = "axel",
                    phoneNumber = "081234567890",
                    password = PasswordHasher.hash("secret123")
                )
            )
        )
        val repo = AuthRepository(
            userDao = userDao,
            sessionStore = FakeSessionStore(),
            otpManager = otpManager,
            otpDispatcher = FakeOtpDispatcher(),
            ioDispatcher = testDispatcher
        )
        repo.login("axel", "secret123")
        return repo
    }

    private class FakeUserDao(initial: List<UserEntity> = emptyList()) : UserDao {
        private val users = initial.toMutableList()
        override suspend fun insertUser(user: UserEntity): Long = user.userId.toLong()
        override suspend fun getUserByUsername(username: String): UserEntity? =
            users.find { it.username == username }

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

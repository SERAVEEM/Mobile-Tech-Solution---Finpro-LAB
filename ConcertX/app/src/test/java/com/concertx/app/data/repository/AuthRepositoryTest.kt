package com.concertx.app.data.repository

import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.otp.OtpDispatcher
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.session.SessionManager
import com.concertx.app.data.session.UserSessionStore
import com.concertx.app.util.AppResult
import com.concertx.app.util.PasswordHasher
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRepositoryTest {

    @Test
    fun register_validUser_hashesPasswordAndPersistsTrimmedFields() = runTest {
        val userDao = FakeUserDao()
        val repo = createRepository(
            userDao = userDao,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        val result = repo.register(
            username = "  axel  ",
            password = "secret123",
            email = "  axel@example.com  ",
            phone = "  081234567890  "
        )

        assertEquals(AppResult.Success(Unit), result)
        val saved = userDao.getUserByUsername("axel")
        assertTrue(saved != null)
        assertEquals("axel", saved!!.username)
        assertEquals("axel@example.com", saved.email)
        assertEquals("081234567890", saved.phoneNumber)
        assertNotEquals("secret123", saved.password)
        assertTrue(PasswordHasher.verify("secret123", saved.password))
    }

    @Test
    fun register_invalidInput_returnsErrorWithoutInserting() = runTest {
        val userDao = FakeUserDao()
        val repo = createRepository(
            userDao = userDao,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        val result = repo.register(
            username = "axel",
            password = "123",
            email = "bad-email",
            phone = "081234567890"
        )

        assertTrue(result is AppResult.Error)
        assertEquals(0, userDao.insertCallCount)
    }

    @Test
    fun register_duplicateUsernameOrInsertFailure_returnsErrorSafely() = runTest {
        val userDao = FakeUserDao()
        val repo = createRepository(
            userDao = userDao,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        assertEquals(
            AppResult.Success(Unit),
            repo.register("axel", "secret1", "axel@example.com", "081234567890")
        )

        val duplicateResult = repo.register("axel", "secret2", "other@example.com", "081234567891")
        assertTrue(duplicateResult is AppResult.Error)
        assertEquals(1, userDao.insertCallCount)

        userDao.onInsertError = { IllegalStateException("UNIQUE constraint failed: Users.Username") }
        val raceResult = repo.register("rina", "secret2", "rina@example.com", "081234567892")
        assertTrue(raceResult is AppResult.Error)
    }

    @Test
    fun login_validCredentials_issuesAndDispatchesOtpWithoutPersistingSession() = runTest {
        val userDao = FakeUserDao()
        val sessionStore = FakeSessionStore()
        val dispatcher = FakeOtpDispatcher()
        var now = 1_000_000L
        val otpManager = OtpManager(
            clock = { now },
            random = fixedRandom(42)
        )
        val repo = createRepository(
            userDao = userDao,
            sessionStore = sessionStore,
            otpManager = otpManager,
            otpDispatcher = dispatcher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        repo.register("axel", "secret123", "axel@example.com", "081234567890")

        val loginResult = repo.login("  axel ", "secret123")

        assertTrue(loginResult is AppResult.Success)
        val challenge = (loginResult as AppResult.Success).data
        assertEquals(1, challenge.userId)
        assertEquals("081234567890", challenge.phoneNumber)
        assertEquals("000042", challenge.dispatchResult.debugOtpCode)
        assertEquals(listOf("081234567890" to "000042"), dispatcher.sentMessages)
        assertFalse(repo.isLoggedIn())
        assertEquals("081234567890", repo.getPendingPhoneNumber())
    }

    @Test
    fun login_invalidCredentialsOrUnknownUser_returnsError() = runTest {
        val userDao = FakeUserDao()
        val dispatcher = FakeOtpDispatcher()
        val repo = createRepository(
            userDao = userDao,
            otpDispatcher = dispatcher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        repo.register("axel", "secret123", "axel@example.com", "081234567890")

        assertTrue(repo.login("", "secret123") is AppResult.Error)
        assertTrue(repo.login("unknown", "secret123") is AppResult.Error)
        assertTrue(repo.login("axel", "wrongpass") is AppResult.Error)
        assertTrue(dispatcher.sentMessages.isEmpty())
    }

    @Test
    fun resendOtp_enforcesCooldownAndDispatchesNewCode() = runTest {
        val userDao = FakeUserDao()
        val dispatcher = FakeOtpDispatcher()
        var now = 1_000_000L
        var nextOtp = 10
        val otpManager = OtpManager(
            clock = { now },
            random = object : SecureRandom() {
                override fun nextInt(bound: Int): Int = nextOtp++
            }
        )
        val repo = createRepository(
            userDao = userDao,
            otpManager = otpManager,
            otpDispatcher = dispatcher,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        assertTrue(repo.resendOtp() is AppResult.Error)

        repo.register("axel", "secret123", "axel@example.com", "081234567890")
        assertTrue(repo.login("axel", "secret123") is AppResult.Success)
        assertEquals(OtpManager.MAX_RESEND_ATTEMPTS, repo.remainingResendAttempts())
        assertEquals(30, repo.remainingCooldownSeconds())

        assertTrue(repo.resendOtp() is AppResult.Error)

        now += OtpManager.RESEND_COOLDOWN_MILLIS
        assertEquals(0, repo.remainingCooldownSeconds())

        val resendResult = repo.resendOtp()
        assertTrue(resendResult is AppResult.Success)
        assertEquals("000011", (resendResult as AppResult.Success).data.debugOtpCode)
        assertEquals(2, repo.remainingResendAttempts())
        assertEquals(2, dispatcher.sentMessages.size)
        assertEquals("081234567890" to "000011", dispatcher.sentMessages.last())
    }

    @Test
    fun verifyOtp_validCode_persistsSessionAndLoadsCurrentUser() = runTest {
        val userDao = FakeUserDao()
        val sessionStore = FakeSessionStore()
        val otpManager = OtpManager(random = fixedRandom(123456))
        val repo = createRepository(
            userDao = userDao,
            sessionStore = sessionStore,
            otpManager = otpManager,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        repo.register("axel", "secret123", "axel@example.com", "081234567890")
        repo.login("axel", "secret123")

        assertTrue(repo.verifyOtp("12") is AppResult.Error)
        assertTrue(repo.verifyOtp("999999") is AppResult.Error)
        assertFalse(repo.isLoggedIn())

        val verifyResult = repo.verifyOtp("123456")
        assertTrue(verifyResult is AppResult.Success)
        val user = (verifyResult as AppResult.Success).data
        assertEquals("axel", user.username)
        assertTrue(repo.isLoggedIn())
        assertEquals(user.userId, repo.getLoggedInUserId())
        assertEquals(user, repo.getCurrentUser())
        assertNull(repo.getPendingPhoneNumber())
    }

    @Test
    fun logout_clearsSessionAndPendingOtp() = runTest {
        val userDao = FakeUserDao()
        val sessionStore = FakeSessionStore()
        val otpManager = OtpManager(random = fixedRandom(555555))
        val repo = createRepository(
            userDao = userDao,
            sessionStore = sessionStore,
            otpManager = otpManager,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )
        repo.register("axel", "secret123", "axel@example.com", "081234567890")
        repo.login("axel", "secret123")
        repo.verifyOtp("555555")
        repo.login("axel", "secret123")

        repo.logout()

        assertFalse(repo.isLoggedIn())
        assertEquals(SessionManager.NO_USER_ID, repo.getLoggedInUserId())
        assertNull(repo.getCurrentUser())
        assertNull(repo.getPendingPhoneNumber())
    }

    @Test(expected = CancellationException::class)
    fun register_rethrowsCancellationException() = runTest {
        val userDao = FakeUserDao().apply {
            onInsertError = { CancellationException("cancelled") }
        }
        val repo = createRepository(
            userDao = userDao,
            ioDispatcher = StandardTestDispatcher(testScheduler)
        )

        repo.register("axel", "secret123", "axel@example.com", "081234567890")
    }

    private fun createRepository(
        userDao: FakeUserDao = FakeUserDao(),
        sessionStore: FakeSessionStore = FakeSessionStore(),
        otpManager: OtpManager = OtpManager(),
        otpDispatcher: FakeOtpDispatcher = FakeOtpDispatcher(),
        ioDispatcher: kotlinx.coroutines.CoroutineDispatcher
    ) = AuthRepository(
        userDao = userDao,
        sessionStore = sessionStore,
        otpManager = otpManager,
        otpDispatcher = otpDispatcher,
        ioDispatcher = ioDispatcher
    )

    private fun fixedRandom(value: Int): SecureRandom = object : SecureRandom() {
        override fun nextInt(bound: Int): Int = value
    }

    private class FakeUserDao : UserDao {
        private val users = mutableListOf<UserEntity>()
        private var nextId = 1
        var insertCallCount = 0
        var onInsertError: (() -> Throwable)? = null

        override suspend fun insertUser(user: UserEntity): Long {
            insertCallCount++
            onInsertError?.invoke()?.let { throw it }
            if (users.any { it.username == user.username }) {
                throw IllegalStateException("Duplicate username: ${user.username}")
            }
            val assigned = user.copy(userId = nextId++)
            users.add(assigned)
            return assigned.userId.toLong()
        }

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

        override fun isLoggedIn(): Boolean =
            userId != SessionManager.NO_USER_ID && !username.isNullOrBlank()

        override fun clearSession() {
            userId = SessionManager.NO_USER_ID
            username = null
        }
    }

    private class FakeOtpDispatcher : OtpDispatcher {
        val sentMessages = mutableListOf<Pair<String, String>>()

        override fun sendOtp(phoneNumber: String, otpCode: String): SmsDispatchResult {
            sentMessages.add(phoneNumber to otpCode)
            return SmsDispatchResult(
                sentViaSmsManager = false,
                debugOtpCode = otpCode,
                statusMessage = "Fake dispatch: $otpCode"
            )
        }
    }
}

package com.concertx.app.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.UserEntity
import com.concertx.app.data.otp.OtpDispatcher
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsDispatchResult
import com.concertx.app.data.session.UserSessionStore
import com.concertx.app.util.AppResult
import com.concertx.app.util.PasswordHasher
import com.concertx.app.util.ValidationResult
import com.concertx.app.util.Validators
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result returned after verifying credentials and issuing an OTP 2FA challenge.
 */
data class LoginOtpChallenge(
    val userId: Int,
    val phoneNumber: String,
    val dispatchResult: SmsDispatchResult
)

/**
 * Repository coordinating user registration, credential login, OTP verification, and session state.
 */
class AuthRepository(
    private val userDao: UserDao,
    private val sessionStore: UserSessionStore,
    private val otpManager: OtpManager,
    private val otpDispatcher: OtpDispatcher,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Validates inputs, enforces username uniqueness, hashes the password, and creates a user account.
     */
    suspend fun register(
        username: String,
        password: String,
        email: String,
        phone: String
    ): AppResult<Unit> {
        val cleanUsername = username.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phone.trim()

        val validation = Validators.validateRegister(cleanUsername, password, cleanEmail, cleanPhone)
        if (validation is ValidationResult.Invalid) {
            return AppResult.Error(validation.message)
        }

        return withContext(ioDispatcher) {
            try {
                if (userDao.getUserByUsername(cleanUsername) != null) {
                    return@withContext AppResult.Error("Username is already taken.")
                }
                val hashedPassword = PasswordHasher.hash(password)
                userDao.insertUser(
                    UserEntity(
                        email = cleanEmail,
                        username = cleanUsername,
                        phoneNumber = cleanPhone,
                        password = hashedPassword
                    )
                )
                AppResult.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteConstraintException) {
                AppResult.Error("Username is already taken.", e)
            } catch (e: Exception) {
                AppResult.Error(e.message ?: "Failed to register account.", e)
            }
        }
    }

    /**
     * Verifies user credentials and dispatches a 6-digit OTP challenge without creating a session yet.
     */
    suspend fun login(username: String, password: String): AppResult<LoginOtpChallenge> {
        val cleanUsername = username.trim()
        val validation = Validators.validateLogin(cleanUsername, password)
        if (validation is ValidationResult.Invalid) {
            return AppResult.Error(validation.message)
        }

        return withContext(ioDispatcher) {
            try {
                val user = userDao.getUserByUsername(cleanUsername)
                if (user == null || !PasswordHasher.verify(password, user.password)) {
                    return@withContext AppResult.Error("Invalid username or password.")
                }

                val otpCode = otpManager.issueOtp(user.userId, user.phoneNumber)
                val dispatchResult = otpDispatcher.sendOtp(user.phoneNumber, otpCode)
                AppResult.Success(
                    LoginOtpChallenge(
                        userId = user.userId,
                        phoneNumber = user.phoneNumber,
                        dispatchResult = dispatchResult
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppResult.Error(e.message ?: "Failed to sign in.", e)
            }
        }
    }

    /**
     * Regenerates and dispatches a fresh OTP when a challenge is active and cooldown permits.
     */
    fun resendOtp(): AppResult<SmsDispatchResult> {
        return when (val otpResult = otpManager.resendOtp()) {
            is AppResult.Success -> {
                val phoneNumber = otpManager.getPendingPhoneNumber()
                    ?: return AppResult.Error("No active OTP session.")
                AppResult.Success(otpDispatcher.sendOtp(phoneNumber, otpResult.data))
            }
            is AppResult.Error -> otpResult
        }
    }

    /**
     * Validates and verifies [code], then loads the authenticated user and persists the active session.
     */
    suspend fun verifyOtp(code: String): AppResult<UserEntity> {
        val validation = Validators.validateOtp(code)
        if (validation is ValidationResult.Invalid) {
            return AppResult.Error(validation.message)
        }

        val verifiedUserId = when (val verifyResult = otpManager.verifyOtp(code)) {
            is AppResult.Success -> verifyResult.data
            is AppResult.Error -> return verifyResult
        }

        return withContext(ioDispatcher) {
            try {
                val user = userDao.getUserById(verifiedUserId)
                    ?: return@withContext AppResult.Error("User account not found.")
                sessionStore.saveSession(user.userId, user.username)
                AppResult.Success(user)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppResult.Error(e.message ?: "Failed to complete sign in.", e)
            }
        }
    }

    /** Returns remaining OTP resend cooldown in seconds. */
    fun remainingCooldownSeconds(): Int = otpManager.remainingCooldownSeconds()

    /** Returns remaining OTP resend attempts for the active challenge. */
    fun remainingResendAttempts(): Int = otpManager.remainingResendAttempts()

    /** Returns the phone number associated with the pending OTP challenge, or null. */
    fun getPendingPhoneNumber(): String? = otpManager.getPendingPhoneNumber()

    /** Returns whether a user session is currently active. */
    fun isLoggedIn(): Boolean = sessionStore.isLoggedIn()

    /** Returns the logged-in user's ID, or [com.concertx.app.data.session.SessionManager.NO_USER_ID]. */
    fun getLoggedInUserId(): Int = sessionStore.getLoggedInUserId()

    /** Fetches the currently logged-in [UserEntity], or null if logged out or missing. */
    suspend fun getCurrentUser(): UserEntity? {
        if (!sessionStore.isLoggedIn()) return null
        val userId = sessionStore.getLoggedInUserId()
        return withContext(ioDispatcher) {
            userDao.getUserById(userId)
        }
    }

    /** Clears the persisted session and any pending OTP challenge. */
    fun logout() {
        sessionStore.clearSession()
        otpManager.clear()
    }
}

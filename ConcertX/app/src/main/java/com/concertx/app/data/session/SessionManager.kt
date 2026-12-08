package com.concertx.app.data.session

import android.content.Context
import android.content.SharedPreferences

/**
 * Contract for persisting and querying the authenticated user's session.
 */
interface UserSessionStore {
    fun saveSession(userId: Int, username: String)
    fun getLoggedInUserId(): Int
    fun getLoggedInUsername(): String?
    fun isLoggedIn(): Boolean
    fun clearSession()
}

/**
 * [SharedPreferences]-backed implementation of [UserSessionStore].
 */
class SessionManager(context: Context) : UserSessionStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun saveSession(userId: Int, username: String) {
        prefs.edit()
            .putInt(KEY_USER_ID, userId)
            .putString(KEY_USERNAME, username)
            .apply()
    }

    override fun getLoggedInUserId(): Int = prefs.getInt(KEY_USER_ID, NO_USER_ID)

    override fun getLoggedInUsername(): String? = prefs.getString(KEY_USERNAME, null)

    override fun isLoggedIn(): Boolean =
        getLoggedInUserId() != NO_USER_ID && !getLoggedInUsername().isNullOrBlank()

    override fun clearSession() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "concertx_session"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        const val NO_USER_ID = -1
    }
}

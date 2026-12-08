package com.concertx.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.concertx.app.data.local.entity.UserEntity

/**
 * Data Access Object for user accounts in the `Users` table.
 */
@Dao
interface UserDao {

    /**
     * Inserts a new user account, aborting on unique constraint conflict.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity): Long

    /**
     * Fetches a user account matching [username], or null if not found.
     */
    @Query("SELECT * FROM Users WHERE Username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    /**
     * Fetches a user account matching [userId], or null if not found.
     */
    @Query("SELECT * FROM Users WHERE UserID = :userId LIMIT 1")
    suspend fun getUserById(userId: Int): UserEntity?
}

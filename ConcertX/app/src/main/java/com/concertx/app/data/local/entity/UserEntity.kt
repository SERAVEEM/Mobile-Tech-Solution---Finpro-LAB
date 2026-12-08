package com.concertx.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a registered user account in the `Users` table.
 */
@Entity(
    tableName = "Users",
    indices = [Index(value = ["Username"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "UserID")
    val userId: Int = 0,
    @ColumnInfo(name = "Email")
    val email: String,
    @ColumnInfo(name = "Username")
    val username: String,
    @ColumnInfo(name = "PhoneNumber")
    val phoneNumber: String,
    @ColumnInfo(name = "Password")
    val password: String
)

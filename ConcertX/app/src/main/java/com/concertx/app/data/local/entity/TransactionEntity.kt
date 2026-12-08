package com.concertx.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity representing a ticket purchase in the `Transaction` table.
 */
@Entity(
    tableName = "Transaction",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["UserID"],
            childColumns = ["UserId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ConcertEntity::class,
            parentColumns = ["ConcertID"],
            childColumns = ["ConcertId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["UserId"]),
        Index(value = ["ConcertId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "TransactionID")
    val transactionId: Int = 0,
    @ColumnInfo(name = "UserId")
    val userId: Int,
    @ColumnInfo(name = "ConcertId")
    val concertId: Int,
    @ColumnInfo(name = "Quantity")
    val quantity: Int
)

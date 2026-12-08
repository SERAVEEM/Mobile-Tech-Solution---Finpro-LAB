package com.concertx.app.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.concertx.app.data.local.entity.TransactionEntity
import com.concertx.app.data.local.model.TransactionWithConcert

/**
 * Data Access Object for ticket purchases in the `Transaction` table.
 * All raw SQL statements quote `` `Transaction` `` because `Transaction` is a SQLite keyword.
 */
@Dao
interface TransactionDao {

    /**
     * Inserts a new ticket purchase and returns its generated row ID.
     */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    /**
     * Observes all ticket purchases joined with concert metadata for [userId], newest first.
     */
    @Query(
        """
        SELECT
            t.TransactionID AS transactionId,
            t.UserId AS userId,
            t.ConcertId AS concertId,
            t.Quantity AS quantity,
            c.Title AS title,
            c.Venue AS venue,
            c.Date AS date,
            c.Image AS image,
            c.Price AS price,
            c.Stock AS currentStock
        FROM `Transaction` t
        INNER JOIN Concerts c ON t.ConcertId = c.ConcertID
        WHERE t.UserId = :userId
        ORDER BY t.TransactionID DESC
        """
    )
    fun getTransactionsWithConcert(userId: Int): LiveData<List<TransactionWithConcert>>

    /**
     * Fetches a transaction record by [transactionId], or null if not found.
     */
    @Query("SELECT * FROM `Transaction` WHERE TransactionID = :transactionId LIMIT 1")
    suspend fun getTransactionById(transactionId: Int): TransactionEntity?

    /**
     * Updates the purchased ticket quantity for [transactionId].
     */
    @Query("UPDATE `Transaction` SET Quantity = :newQuantity WHERE TransactionID = :transactionId")
    suspend fun updateQuantity(transactionId: Int, newQuantity: Int)

    /**
     * Deletes the transaction matching [transactionId].
     */
    @Query("DELETE FROM `Transaction` WHERE TransactionID = :transactionId")
    suspend fun deleteTransaction(transactionId: Int)
}

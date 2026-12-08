package com.concertx.app.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.concertx.app.data.local.entity.ConcertEntity

/**
 * Data Access Object for concert listings in the `Concerts` table.
 */
@Dao
interface ConcertDao {

    /**
     * Seeds concert rows while ignoring duplicates so local stock edits are preserved.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(concerts: List<ConcertEntity>)

    /**
     * Returns the total number of stored concerts.
     */
    @Query("SELECT COUNT(*) FROM Concerts")
    suspend fun getConcertCount(): Int

    /**
     * Observes all concerts ordered by `ConcertID`.
     */
    @Query("SELECT * FROM Concerts ORDER BY ConcertID ASC")
    fun getAllConcerts(): LiveData<List<ConcertEntity>>

    /**
     * Fetches a single concert by [concertId], or null if not found.
     */
    @Query("SELECT * FROM Concerts WHERE ConcertID = :concertId LIMIT 1")
    suspend fun getConcertById(concertId: Int): ConcertEntity?

    /**
     * Observes a single concert by [concertId].
     */
    @Query("SELECT * FROM Concerts WHERE ConcertID = :concertId LIMIT 1")
    fun observeConcertById(concertId: Int): LiveData<ConcertEntity?>

    /**
     * Updates the remaining ticket stock for [concertId].
     */
    @Query("UPDATE Concerts SET Stock = :newStock WHERE ConcertID = :concertId")
    suspend fun updateStock(concertId: Int, newStock: Int)

    /**
     * Performs a case-insensitive partial search across `Title`, `Artist`, and `City`.
     */
    @Query(
        """
        SELECT * FROM Concerts
        WHERE LOWER(Title) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(Artist) LIKE '%' || LOWER(:query) || '%'
           OR LOWER(City) LIKE '%' || LOWER(:query) || '%'
        ORDER BY ConcertID ASC
        """
    )
    fun searchConcerts(query: String): LiveData<List<ConcertEntity>>
}

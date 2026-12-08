package com.concertx.app.data.repository

import androidx.lifecycle.LiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.remote.ConcertRemoteDataSource
import com.concertx.app.util.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository managing concert catalog seeding, observation, and search.
 */
class ConcertRepository(
    private val concertDao: ConcertDao,
    private val remoteDataSource: ConcertRemoteDataSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    /**
     * Performs a Seed-Once sync: skips network when concerts already exist locally, otherwise
     * fetches the remote catalog and inserts it with `OnConflictStrategy.IGNORE`.
     */
    suspend fun syncConcertsIfNeeded(): AppResult<Unit> = withContext(ioDispatcher) {
        try {
            if (concertDao.getConcertCount() > 0) {
                return@withContext AppResult.Success(Unit)
            }
            val concerts = remoteDataSource.fetchConcerts()
            concertDao.insertAll(concerts)
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Failed to sync concerts.", e)
        }
    }

    /** Observes all cached concerts ordered by ID. */
    fun getAllConcerts(): LiveData<List<ConcertEntity>> = concertDao.getAllConcerts()

    /** Observes a single concert matching [concertId]. */
    fun observeConcertById(concertId: Int): LiveData<ConcertEntity?> =
        concertDao.observeConcertById(concertId)

    /** Fetches a single concert matching [concertId], or null if not found. */
    suspend fun getConcertById(concertId: Int): ConcertEntity? = withContext(ioDispatcher) {
        concertDao.getConcertById(concertId)
    }

    /**
     * Observes concerts matching [query] across title, artist, and city, or all concerts if blank.
     */
    fun searchConcerts(query: String): LiveData<List<ConcertEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) {
            getAllConcerts()
        } else {
            concertDao.searchConcerts(trimmed)
        }
    }
}

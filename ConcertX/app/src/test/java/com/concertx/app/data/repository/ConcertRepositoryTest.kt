package com.concertx.app.data.repository

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.remote.ConcertRemoteDataSource
import com.concertx.app.util.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConcertRepositoryTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Test
    fun syncConcertsIfNeeded_seedsFromRemoteWhenDatabaseEmpty() = runTest {
        val remoteConcerts = listOf(
            concert(id = 1, title = "LANY Live", artist = "LANY", city = "Jakarta", stock = 10),
            concert(id = 2, title = "Tulus Tour", artist = "Tulus", city = "Bandung", stock = 5)
        )
        val dao = FakeConcertDao()
        val remote = FakeRemoteDataSource { remoteConcerts }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        val result = repo.syncConcertsIfNeeded()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(1, remote.fetchCallCount)
        assertEquals(2, dao.getConcertCount())
        assertEquals(remoteConcerts, repo.getAllConcerts().value)
    }

    @Test
    fun syncConcertsIfNeeded_skipsNetworkWhenAlreadySeeded() = runTest {
        val localConcert = concert(id = 1, title = "LANY Live", artist = "LANY", city = "Jakarta", stock = 3)
        val dao = FakeConcertDao(listOf(localConcert))
        val remote = FakeRemoteDataSource {
            listOf(concert(id = 1, title = "LANY Live", artist = "LANY", city = "Jakarta", stock = 99))
        }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        val result = repo.syncConcertsIfNeeded()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(0, remote.fetchCallCount)
        assertEquals(3, repo.getConcertById(1)?.stock)
    }

    @Test
    fun syncConcertsIfNeeded_returnsErrorWhenRemoteFails() = runTest {
        val dao = FakeConcertDao()
        val remote = FakeRemoteDataSource { throw IllegalStateException("Network timeout") }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        val result = repo.syncConcertsIfNeeded()

        assertTrue(result is AppResult.Error)
        assertEquals("Network timeout", (result as AppResult.Error).message)
        assertEquals(0, dao.getConcertCount())
    }

    @Test(expected = CancellationException::class)
    fun syncConcertsIfNeeded_rethrowsCancellationException() = runTest {
        val dao = FakeConcertDao()
        val remote = FakeRemoteDataSource { throw CancellationException("Job cancelled") }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        repo.syncConcertsIfNeeded()
    }

    @Test
    fun observeAndGetConcertById_returnExpectedConcertOrNull() = runTest {
        val lany = concert(id = 1, title = "LANY Live", artist = "LANY", city = "Jakarta", stock = 8)
        val dao = FakeConcertDao(listOf(lany))
        val remote = FakeRemoteDataSource { emptyList() }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        assertEquals(lany, repo.observeConcertById(1).value)
        assertEquals(lany, repo.getConcertById(1))
        assertNull(repo.observeConcertById(99).value)
        assertNull(repo.getConcertById(99))
    }

    @Test
    fun searchConcerts_blankUsesGetAllAndNonBlankTrimsQuery() = runTest {
        val concerts = listOf(
            concert(id = 1, title = "LANY Live", artist = "LANY", city = "Jakarta", stock = 8),
            concert(id = 2, title = "Tulus Tour", artist = "Tulus", city = "Bandung", stock = 4)
        )
        val dao = FakeConcertDao(concerts)
        val remote = FakeRemoteDataSource { emptyList() }
        val repo = ConcertRepository(dao, remote, StandardTestDispatcher(testScheduler))

        val blankResult = repo.searchConcerts("   ")
        assertEquals(concerts, blankResult.value)
        assertEquals(0, dao.searchCallCount)

        val trimmedResult = repo.searchConcerts("  bandung  ")
        assertEquals(listOf(concerts[1]), trimmedResult.value)
        assertEquals(1, dao.searchCallCount)
        assertEquals("bandung", dao.lastSearchQuery)
    }

    private fun concert(
        id: Int,
        title: String,
        artist: String,
        city: String,
        stock: Int
    ) = ConcertEntity(
        concertId = id,
        title = title,
        artist = artist,
        venue = "Venue $id",
        city = city,
        latitude = -6.2,
        longitude = 106.8,
        date = "2026-12-01",
        price = 500_000,
        image = "lany",
        description = "Concert $id",
        stock = stock
    )

    private class FakeRemoteDataSource(
        private val provider: suspend () -> List<ConcertEntity>
    ) : ConcertRemoteDataSource {
        var fetchCallCount = 0

        override suspend fun fetchConcerts(): List<ConcertEntity> {
            fetchCallCount++
            return provider()
        }
    }

    private class FakeConcertDao(initial: List<ConcertEntity> = emptyList()) : ConcertDao {
        private val items = initial.toMutableList()
        private val allLiveData = MutableLiveData(items.sortedBy { it.concertId })
        var searchCallCount = 0
        var lastSearchQuery: String? = null

        override suspend fun insertAll(concerts: List<ConcertEntity>) {
            for (concert in concerts) {
                if (items.none { it.concertId == concert.concertId }) {
                    items.add(concert)
                }
            }
            allLiveData.value = items.sortedBy { it.concertId }
        }

        override suspend fun getConcertCount(): Int = items.size

        override fun getAllConcerts(): LiveData<List<ConcertEntity>> = allLiveData

        override suspend fun getConcertById(concertId: Int): ConcertEntity? =
            items.find { it.concertId == concertId }

        override fun observeConcertById(concertId: Int): LiveData<ConcertEntity?> =
            MutableLiveData(items.find { it.concertId == concertId })

        override suspend fun updateStock(concertId: Int, newStock: Int) {
            val idx = items.indexOfFirst { it.concertId == concertId }
            if (idx >= 0) {
                items[idx] = items[idx].copy(stock = newStock)
                allLiveData.value = items.sortedBy { it.concertId }
            }
        }

        override fun searchConcerts(query: String): LiveData<List<ConcertEntity>> {
            searchCallCount++
            lastSearchQuery = query
            val q = query.lowercase()
            return MutableLiveData(
                items.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.city.lowercase().contains(q)
                }.sortedBy { it.concertId }
            )
        }
    }
}

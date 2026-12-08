package com.concertx.app.data.remote

import android.content.Context
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.toolbox.JsonArrayRequest
import com.android.volley.toolbox.Volley
import com.concertx.app.data.local.entity.ConcertEntity
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Contract for fetching the remote concert catalog.
 */
interface ConcertRemoteDataSource {
    /**
     * Fetches the list of concerts from the remote data source.
     */
    suspend fun fetchConcerts(): List<ConcertEntity>
}

/**
 * Volley-backed implementation of [ConcertRemoteDataSource] fetching concerts from GitHub Gist.
 */
class VolleyConcertService(context: Context) : ConcertRemoteDataSource {

    private val requestQueue: RequestQueue =
        Volley.newRequestQueue(context.applicationContext)

    override suspend fun fetchConcerts(): List<ConcertEntity> =
        suspendCancellableCoroutine { continuation ->
            val request = JsonArrayRequest(
                Request.Method.GET,
                CONCERTS_URL,
                null,
                { response ->
                    if (!continuation.isActive) return@JsonArrayRequest
                    try {
                        continuation.resume(ConcertJsonParser.parse(response))
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    }
                },
                { error ->
                    if (!continuation.isActive) return@JsonArrayRequest
                    continuation.resumeWithException(error)
                }
            )

            continuation.invokeOnCancellation { request.cancel() }
            requestQueue.add(request)
        }

    companion object {
        const val CONCERTS_URL =
            "https://gist.githubusercontent.com/axelkrnwn/31139c9cfee4aca4acee3a36907a8c7e/raw/f4be1d6783d4331363e92b1bc450bf77259ea07c/concertx.json"
    }
}

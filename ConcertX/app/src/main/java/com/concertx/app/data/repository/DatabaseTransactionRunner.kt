package com.concertx.app.data.repository

import androidx.room.withTransaction
import com.concertx.app.data.local.AppDatabase

/**
 * Abstraction for executing database operations inside an atomic transaction.
 */
interface DatabaseTransactionRunner {
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}

/**
 * Room-backed [DatabaseTransactionRunner] delegating to [AppDatabase.withTransaction].
 */
class RoomTransactionRunner(
    private val database: AppDatabase
) : DatabaseTransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R =
        database.withTransaction { block() }
}

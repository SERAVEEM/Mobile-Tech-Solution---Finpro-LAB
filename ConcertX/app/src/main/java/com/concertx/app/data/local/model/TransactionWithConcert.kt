package com.concertx.app.data.local.model

/**
 * Joined projection combining a user's ticket transaction with its concert details.
 */
data class TransactionWithConcert(
    val transactionId: Int,
    val userId: Int,
    val concertId: Int,
    val quantity: Int,
    val title: String,
    val venue: String,
    val date: String,
    val image: String,
    val price: Int,
    val currentStock: Int
)

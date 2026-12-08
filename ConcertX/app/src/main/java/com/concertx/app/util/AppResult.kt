package com.concertx.app.util

/**
 * Represents the outcome of an operation that can either succeed with [data] or fail with an error [message].
 */
sealed class AppResult<out T> {
    data class Success<out T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val cause: Throwable? = null) : AppResult<Nothing>()
}

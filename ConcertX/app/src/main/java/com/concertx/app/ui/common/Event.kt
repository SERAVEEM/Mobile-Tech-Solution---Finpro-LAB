package com.concertx.app.ui.common

/**
 * Wrapper for one-shot UI events (navigation, snackbars, inline action feedback)
 * delivered through [androidx.lifecycle.LiveData].
 */
open class Event<out T>(private val content: T) {

    var hasBeenHandled = false
        private set

    /**
     * Returns the content once and marks it handled, or `null` if already consumed.
     */
    fun getContentIfNotHandled(): T? {
        if (hasBeenHandled) return null
        hasBeenHandled = true
        return content
    }

    /**
     * Returns the underlying content even if it has already been handled.
     */
    fun peekContent(): T = content
}

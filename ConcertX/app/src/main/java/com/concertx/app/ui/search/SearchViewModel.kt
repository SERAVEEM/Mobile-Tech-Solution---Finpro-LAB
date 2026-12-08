package com.concertx.app.ui.search

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.repository.ConcertRepository

/**
 * ViewModel driving reactive concert search across title, artist, and city.
 */
class SearchViewModel(
    private val concertRepository: ConcertRepository
) : ViewModel() {

    private val searchQuery = MutableLiveData("")

    val searchResults: LiveData<List<ConcertEntity>> = searchQuery.switchMap { query ->
        concertRepository.searchConcerts(query)
    }

    /** Updates the search [query] to trigger reactive filtering. */
    fun setSearchQuery(query: String) {
        if (searchQuery.value != query) {
            searchQuery.value = query
        }
    }
}

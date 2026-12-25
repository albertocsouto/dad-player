package com.dadplayer.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.dadplayer.R
import com.dadplayer.podcasts.Category
import com.dadplayer.podcasts.Directory
import com.dadplayer.podcasts.DirectoryPodcast
import com.dadplayer.podcasts.PodcastCountry
import com.dadplayer.podcasts.YouTube
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TYPING_PAUSE_MS = 500L

/** A search for some [text] or, without any, the chart of a [category]. Both depend on the [country]. */
data class DirectoryQuery(val text: String, val category: Category?, val country: String)

sealed interface SearchState {
    val query: DirectoryQuery

    data class Loading(override val query: DirectoryQuery) : SearchState

    data class Results(override val query: DirectoryQuery, val podcasts: List<DirectoryPodcast>) : SearchState

    data class Failed(override val query: DirectoryQuery, @StringRes val why: Int) : SearchState

    /** The text is the address of a podcast, so there is nothing to search. */
    data class Address(override val query: DirectoryQuery) : SearchState
}

/** Searches the podcast directory, and keeps the results while the user visits one of them. */
class PodcastFinder(private val country: PodcastCountry, text: String = "", category: Category = Category.ALL) {
    var text by mutableStateOf(text)
    var category by mutableStateOf(category)
    val query get() = text.trim().let { words -> DirectoryQuery(words, category.takeIf { words.isEmpty() }, country.current) }

    /** The results of the last search, which stay on screen while the next one [isLoading]. */
    var state by mutableStateOf<SearchState>(SearchState.Loading(query))
        private set
    var isLoading by mutableStateOf(false)
        private set

    /** Runs the current [query]. Waits for the user to stop typing, so the caller must cancel it when the query changes. */
    suspend fun search() {
        val current = query
        val isUpToDate = state is SearchState.Results && state.query == current
        if (isUpToDate) return finish(state)
        if (isAddress(current.text)) return finish(SearchState.Address(current))
        if (state is SearchState.Loading) state = SearchState.Loading(current)
        isLoading = true
        if (current.text.isNotEmpty()) delay(TYPING_PAUSE_MS)
        finish(withContext(Dispatchers.IO) { request(current) })
    }

    private fun request(query: DirectoryQuery): SearchState = try {
        SearchState.Results(query, query.category?.let { Directory.top(it, query.country) } ?: Directory.search(query.text, query.country))
    } catch (_: UnknownHostException) {
        SearchState.Failed(query, R.string.no_internet)
    } catch (_: Exception) {
        SearchState.Failed(query, R.string.directory_fails)
    }

    private fun finish(result: SearchState) {
        state = result
        isLoading = false
    }

    companion object {
        fun saver(country: PodcastCountry) = listSaver<PodcastFinder, String>(
            save = { listOf(it.text, it.category.name) },
            restore = { (text, category) -> PodcastFinder(country, text, Category.valueOf(category)) },
        )
    }
}

fun isAddress(text: String) = "://" in text || text.startsWith("www.") || YouTube.link(text) != null

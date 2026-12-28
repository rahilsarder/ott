package com.ott.tv.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface SearchUiState {
    /** The query is too short to be worth a request. */
    data object Idle : SearchUiState

    /** [isSearching] is true while a newer request is in flight; [titles] is whatever was on
     *  screen before it started, so the pane does not blink empty between keystrokes. */
    data class Results(
        val query: String,
        val titles: List<TitleCard>,
        val isSearching: Boolean = false,
    ) : SearchUiState

    data class Error(val message: String) : SearchUiState
}

/** Mirrors MIN_SEARCH_LENGTH in packages/shared/src/search.ts. The server returns an empty
 *  result set below this, so a shorter query is not worth the round trip. */
private const val MIN_QUERY_LENGTH = 2

/** Matches the web client's own debounce. On a D-pad each character costs a deliberate press,
 *  so this mostly coalesces the burst while someone walks across the grid to the next letter. */
private const val DEBOUNCE_MS = 280L

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _uiState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    /** A whole query at once: picking a recent search. */
    fun setText(text: String) = setQuery(text)

    fun append(char: Char) = setQuery(_query.value + char)

    /** Refused on an empty query so a stray press cannot produce a leading space. */
    fun space() {
        if (_query.value.isNotEmpty()) setQuery(_query.value + ' ')
    }

    fun backspace() {
        if (_query.value.isNotEmpty()) setQuery(_query.value.dropLast(1))
    }

    private fun setQuery(next: String) {
        _query.value = next
        val trimmed = next.trim()

        // Cancelled synchronously, before any delay elapses, so a burst of keypresses leaves
        // exactly one surviving job — the one carrying the final query.
        searchJob?.cancel()

        if (trimmed.length < MIN_QUERY_LENGTH) {
            _uiState.value = SearchUiState.Idle
            return
        }

        val previous = _uiState.value as? SearchUiState.Results
        _uiState.value = SearchUiState.Results(
            query = trimmed,
            titles = previous?.titles.orEmpty(),
            isSearching = true,
        )

        searchJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            _uiState.value = try {
                val response = safeCall(json) { api.search(trimmed) }
                SearchUiState.Results(query = trimmed, titles = response.titles)
            } catch (e: ApiException) {
                SearchUiState.Error(e.message ?: "Couldn't search right now.")
            } catch (_: Exception) {
                SearchUiState.Error("Couldn't search right now.")
            }
        }
    }
}

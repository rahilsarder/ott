package com.ott.tv.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.BrowseFacets
import com.ott.tv.data.model.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface BrowseUiState {
    data object Loading : BrowseUiState
    data class Loaded(
        val items: List<TitleCard>,
        val facets: BrowseFacets,
        val genre: String?,
        val language: String?,
        val sort: String,
        val nextCursor: String?,
        val isLoadingMore: Boolean = false,
        val isRefreshing: Boolean = false,
        val total: Int = 0,
    ) : BrowseUiState
    data class Error(val message: String) : BrowseUiState
}

private const val DEFAULT_SORT = "recent"

@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private var lockedType: String = ""
    private var initialized = false

    // Tracked here rather than read back from _uiState.value: that's unavailable whenever the
    // state is Loading or Error, which would make retry() (and every setter, immediately after a
    // failure) unable to recover the filters it's supposed to keep. Updated synchronously the
    // moment each setter is called, so load() always sees the latest intent regardless of what
    // the in-flight or most recent request's outcome was.
    private var genre: String? = null
    private var language: String? = null
    private var sort: String = DEFAULT_SORT

    private val _uiState = MutableStateFlow<BrowseUiState>(BrowseUiState.Loading)
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    /** Movies/Series are separate nav destinations rather than one parameterized route (so the
     *  nav rail's own-route-selected highlighting keeps working), so there is no nav-arg to read
     *  this from via SavedStateHandle. The composable calls this once on first composition
     *  instead; the guard makes any later call (e.g. recomposition) a no-op, the same effective
     *  shape as every other screen's `init { load() }`. */
    fun initialize(type: String) {
        if (initialized) return
        initialized = true
        lockedType = type
        load()
    }

    fun setGenre(newGenre: String?) {
        genre = newGenre
        load()
    }

    fun setLanguage(newLanguage: String?) {
        language = newLanguage
        load()
    }

    fun setSort(newSort: String) {
        sort = newSort
        load()
    }

    fun clearFilters() {
        genre = null
        language = null
        sort = DEFAULT_SORT
        load()
    }

    /** Re-runs the last request with whatever filters are currently stored — a genuine retry,
     *  including right after the very first load fails, when there has never been a Loaded state
     *  to read filters back out of. */
    fun retry() = load()

    private fun load() {
        // A filter change keeps the current results on screen while the new ones are fetched.
        // Swapping the whole screen out for a spinner also removed every focusable in the
        // content area, which dumped focus into the nav rail.
        val previous = _uiState.value as? BrowseUiState.Loaded
        viewModelScope.launch {
            _uiState.value = previous?.copy(isRefreshing = true) ?: BrowseUiState.Loading
            _uiState.value = try {
                val response = safeCall(json) {
                    api.browse(type = lockedType, genre = genre, language = language, sort = sort, cursor = null)
                }
                BrowseUiState.Loaded(
                    items = response.items,
                    facets = response.facets,
                    genre = genre,
                    language = language,
                    sort = sort,
                    nextCursor = response.nextCursor,
                    total = response.total,
                )
            } catch (e: ApiException) {
                BrowseUiState.Error(e.message ?: "Couldn't load titles.")
            } catch (_: Exception) {
                BrowseUiState.Error("Couldn't load titles.")
            }
        }
    }

    fun loadMore() {
        val current = _uiState.value as? BrowseUiState.Loaded ?: return
        val cursor = current.nextCursor ?: return
        if (current.isLoadingMore) return
        _uiState.value = current.copy(isLoadingMore = true)
        viewModelScope.launch {
            _uiState.value = try {
                val response = safeCall(json) {
                    api.browse(
                        type = lockedType,
                        genre = current.genre,
                        language = current.language,
                        sort = current.sort,
                        cursor = cursor,
                    )
                }
                current.copy(
                    items = current.items + response.items,
                    facets = response.facets,
                    nextCursor = response.nextCursor,
                    isLoadingMore = false,
                )
            } catch (_: Exception) {
                // Best-effort — a transient blip mid-scroll shouldn't clear what's already on
                // screen. isLoadingMore resets so the next scroll-near-end can retry.
                current.copy(isLoadingMore = false)
            }
        }
    }
}

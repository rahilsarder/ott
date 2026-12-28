package com.ott.tv.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.FacetBucket
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.browse.shortlistLanguages
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** [language] and [languageTitles] are set once a language tile has been chosen. */
data class SearchIdleState(
    val recent: List<String> = emptyList(),
    val languages: List<FacetBucket> = emptyList(),
    val trending: List<TitleCard> = emptyList(),
    val language: FacetBucket? = null,
    val languageTitles: List<TitleCard> = emptyList(),
)

/** What the right-hand side of Search shows before anything is typed. All of it is optional:
 *  a failed request just leaves its section out. */
@HiltViewModel
class SearchIdleViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    private val store: RecentSearches,
) : ViewModel() {

    private val _state = MutableStateFlow(SearchIdleState(recent = store.all()))
    val state: StateFlow<SearchIdleState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching { safeCall(json) { api.browse(type = "MOVIE", limit = 1) } }.onSuccess { response ->
                _state.update { it.copy(languages = shortlistLanguages(response.facets.language)) }
            }
        }
        viewModelScope.launch {
            runCatching { safeCall(json) { api.home() } }.onSuccess { home ->
                val trending = home.rails.firstOrNull { it.kind == "trending" }?.titles.orEmpty()
                _state.update { it.copy(trending = trending.take(8)) }
            }
        }
    }

    fun remember(query: String) {
        store.add(query)
        _state.update { it.copy(recent = store.all()) }
    }

    fun openLanguage(bucket: FacetBucket) {
        _state.update { it.copy(language = bucket, languageTitles = emptyList()) }
        viewModelScope.launch {
            runCatching { safeCall(json) { api.browse(type = "MOVIE", language = bucket.value, limit = 24) } }
                .onSuccess { response -> _state.update { it.copy(languageTitles = response.items) } }
        }
    }
}

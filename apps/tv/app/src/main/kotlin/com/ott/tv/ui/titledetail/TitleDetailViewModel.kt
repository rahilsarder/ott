package com.ott.tv.ui.titledetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface TitleDetailUiState {
    data object Loading : TitleDetailUiState
    data class Loaded(val detail: TitleDetail, val moreLikeThis: List<TitleCard>) : TitleDetailUiState
    data class Error(val message: String) : TitleDetailUiState
}

@HiltViewModel
class TitleDetailViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val slug: String = savedStateHandle.get<String>("slug").orEmpty()

    private val _uiState = MutableStateFlow<TitleDetailUiState>(TitleDetailUiState.Loading)
    val uiState: StateFlow<TitleDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = TitleDetailUiState.Loading
            _uiState.value = try {
                val detail = safeCall(json) { api.titleDetail(slug) }
                TitleDetailUiState.Loaded(detail = detail, moreLikeThis = fetchMoreLikeThis(detail))
            } catch (e: ApiException) {
                TitleDetailUiState.Error(e.message ?: "Couldn't load this title.")
            } catch (_: Exception) {
                TitleDetailUiState.Error("Couldn't load this title.")
            }
        }
    }

    // A failure here should not sink the whole screen — the hero, cast, crew and
    // episodes are all still perfectly showable without a "more like this" rail.
    private suspend fun fetchMoreLikeThis(detail: TitleDetail): List<TitleCard> {
        val genre = detail.genres.firstOrNull() ?: return emptyList()
        return try {
            safeCall(json) { api.browseByGenre(genre.slug) }
                .items
                .filter { it.id != detail.id }
                .distinctBy { it.id }
                .take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleWatchlist() {
        val current = _uiState.value as? TitleDetailUiState.Loaded ?: return
        val addingToWatchlist = !current.detail.inWatchlist
        _uiState.value = current.copy(detail = current.detail.copy(inWatchlist = addingToWatchlist))

        viewModelScope.launch {
            try {
                if (addingToWatchlist) {
                    safeCall(json) { api.addToWatchlist(WatchlistRequest(current.detail.id)) }
                } else {
                    safeCall(json) { api.removeFromWatchlist(current.detail.id) }
                }
            } catch (_: Exception) {
                _uiState.value = current
            }
        }
    }
}

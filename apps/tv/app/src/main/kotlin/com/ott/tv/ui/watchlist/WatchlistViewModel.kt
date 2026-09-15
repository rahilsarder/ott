package com.ott.tv.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface WatchlistUiState {
    data object Loading : WatchlistUiState
    data class Loaded(val titles: List<TitleCard>) : WatchlistUiState
    data class Error(val message: String) : WatchlistUiState
}

@HiltViewModel
class WatchlistViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow<WatchlistUiState>(WatchlistUiState.Loading)
    val uiState: StateFlow<WatchlistUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = WatchlistUiState.Loading
            _uiState.value = try {
                WatchlistUiState.Loaded(safeCall(json) { api.watchlist() })
            } catch (e: ApiException) {
                WatchlistUiState.Error(e.message ?: "Couldn't load your watchlist.")
            } catch (_: Exception) {
                WatchlistUiState.Error("Couldn't load your watchlist.")
            }
        }
    }
}

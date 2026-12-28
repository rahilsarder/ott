package com.ott.tv.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.Channel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface ChannelsUiState {
    data object Loading : ChannelsUiState
    data class Loaded(val channels: List<Channel>) : ChannelsUiState
    data object Error : ChannelsUiState
}

/** Used by the Live screen and by the channel strip inside the player. */
@HiltViewModel
class ChannelsViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ChannelsUiState>(ChannelsUiState.Loading)
    val uiState: StateFlow<ChannelsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = ChannelsUiState.Loading
            _uiState.value = runCatching { safeCall(json) { api.channels() } }
                .map { groups -> ChannelsUiState.Loaded(groups.flatMap { it.channels }.sortedBy { it.sortOrder }) }
                .getOrDefault(ChannelsUiState.Error)
        }
    }
}

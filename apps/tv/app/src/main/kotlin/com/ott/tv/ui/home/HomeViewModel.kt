package com.ott.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.Rail
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.progress.ProgressReporter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Loaded(val billboard: TitleCard?, val rails: List<Rail>) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    private val progressReporter: ProgressReporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            _uiState.value = fetch()
        }
    }

    /**
     * Re-fetches while keeping what's on screen — no skeleton, no lost focus — and keeps it on
     * failure. Home stays alive underneath every screen opened from it, so without this Carry on
     * watching only ever showed what was true at app launch. Waits for any progress save still in
     * flight (the one sent as the player closed) so the rail reflects it.
     */
    fun refresh() {
        if (_uiState.value !is HomeUiState.Loaded) return
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            progressReporter.awaitPending()
            val fresh = fetch()
            if (fresh is HomeUiState.Loaded) _uiState.value = fresh
        }
    }

    private suspend fun fetch(): HomeUiState = try {
        val home = safeCall(json) { api.home() }
        // Rails with nothing in them would render as a bare heading above a
        // gap — the server sends them for shelves a profile hasn't filled yet.
        HomeUiState.Loaded(
            billboard = home.billboard,
            rails = home.rails.filter {
                !it.titles.isNullOrEmpty() ||
                    !it.continueItems.isNullOrEmpty() ||
                    !it.channels.isNullOrEmpty()
            },
        )
    } catch (e: ApiException) {
        HomeUiState.Error(e.message ?: "Couldn't load home.")
    } catch (_: Exception) {
        HomeUiState.Error("Couldn't load home.")
    }
}

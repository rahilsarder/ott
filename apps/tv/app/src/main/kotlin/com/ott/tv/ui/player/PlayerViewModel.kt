package com.ott.tv.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.data.model.PlaybackSession
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface PlayerUiState {
    data object Loading : PlayerUiState
    data class Loaded(val session: PlaybackSession) : PlayerUiState
    data class Error(val message: String) : PlayerUiState
}

/** A manifest is re-minted once it is within this long of expiring. */
private const val REMINT_MARGIN_MS = 60_000L

/** Matches the web player's own DEFAULT_CREDITS_LEAD_SEC. */
private const val DEFAULT_CREDITS_LEAD_SEC = 60

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val kind: String = savedStateHandle.get<String>("kind").orEmpty()
    private val id: String = savedStateHandle.get<String>("id").orEmpty()

    private val _uiState = MutableStateFlow<PlayerUiState>(PlayerUiState.Loading)
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = PlayerUiState.Loading
            _uiState.value = try {
                PlayerUiState.Loaded(safeCall(json) { api.createPlaybackSession(kind, id) })
            } catch (e: ApiException) {
                PlayerUiState.Error(e.message ?: "Couldn't start playback.")
            } catch (_: Exception) {
                PlayerUiState.Error("Couldn't start playback.")
            }
        }
    }

    /** ExoPlayer itself reports a failure (manifest fetch, unsupported stream, etc.) — distinct
     *  from a session-fetch failure, but rendered identically via the same Error state. */
    fun onPlayerError(message: String) {
        _uiState.value = PlayerUiState.Error(message)
    }

    fun reportProgress(positionSec: Int, durationSec: Int) {
        val session = (_uiState.value as? PlayerUiState.Loaded)?.session ?: return
        if (session.isLive) return
        viewModelScope.launch {
            try {
                safeCall(json) {
                    api.reportProgress(HeartbeatRequest(session.kind, session.id, positionSec, durationSec))
                }
            } catch (_: Exception) {
                // Best-effort — a missed heartbeat is not worth interrupting playback for.
            }
        }
    }

    /** A failed re-mint is intentionally silent (see the design spec): the current manifest is
     *  still valid until it actually expires, so a transient network blip should not interrupt
     *  someone mid-movie. */
    fun remintIfNeeded(nowMs: Long = System.currentTimeMillis()) {
        val current = (_uiState.value as? PlayerUiState.Loaded)?.session ?: return
        if (current.expiresAt - nowMs >= REMINT_MARGIN_MS) return
        viewModelScope.launch {
            try {
                val fresh = safeCall(json) { api.createPlaybackSession(kind, id) }
                _uiState.value = PlayerUiState.Loaded(fresh)
            } catch (_: Exception) {
                // Logged implicitly by safeCall's own error path; nothing further to do here.
            }
        }
    }

    fun shouldShowNextEpisodePrompt(positionSec: Int, durationSec: Int): Boolean {
        val session = (_uiState.value as? PlayerUiState.Loaded)?.session ?: return false
        if (session.nextEpisodeId == null) return false
        val leadSec = session.creditsLeadSec ?: DEFAULT_CREDITS_LEAD_SEC
        return durationSec - positionSec <= leadSec
    }
}

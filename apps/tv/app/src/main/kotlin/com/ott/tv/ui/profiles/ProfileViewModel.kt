package com.ott.tv.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.auth.SessionRepository
import com.ott.tv.data.model.Profile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val session: SessionRepository,
) : ViewModel() {

    val profile: StateFlow<Profile?> = session.state
        .map { it.profile }
        .stateIn(viewModelScope, SharingStarted.Eagerly, session.state.value.profile)

    /** Synchronous — SessionRepository.clearProfile() does no I/O, just an
     *  in-memory + SharedPreferences write, so this needs no coroutine. */
    fun switchProfile() {
        session.clearProfile()
    }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}

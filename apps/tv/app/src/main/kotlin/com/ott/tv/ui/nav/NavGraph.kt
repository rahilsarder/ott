package com.ott.tv.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.pairing.PairingScreen
import com.ott.tv.ui.profiles.ProfilePickerScreen
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

/**
 * Root gate. Selecting a profile needs no navigation call — SessionRepository
 * updates SessionState.profile and this recomposes straight into MainScaffold.
 */
@Composable
fun OttNavGraph(rootViewModel: RootViewModel = hiltViewModel()) {
    val sessionState by rootViewModel.session.state.collectAsState()

    when {
        !sessionState.ready -> LoadingScreen()
        sessionState.user == null -> PairingScreen()
        sessionState.profile == null -> ProfilePickerScreen()
        else -> MainScaffold()
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(Night),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "Loading…", color = Bone)
    }
}

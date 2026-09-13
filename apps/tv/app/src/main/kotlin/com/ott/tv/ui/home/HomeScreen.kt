package com.ott.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.ui.home.components.HeroSection
import com.ott.tv.ui.home.components.HomeSkeleton
import com.ott.tv.ui.home.components.RailRow
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun HomeScreen(
    onTitleClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    // Opening on Play rather than the first rail card: focusing a card below the
    // hero would immediately scroll the hero off screen. Rails are one D-pad press
    // down from here.
    val heroFocusRequester = remember { FocusRequester() }
    val hasBillboard = (state as? HomeUiState.Loaded)?.billboard != null
    LaunchedEffect(hasBillboard) {
        if (hasBillboard) runCatching { heroFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is HomeUiState.Loading -> HomeSkeleton()

            is HomeUiState.Error -> HomeError(message = current.message, onRetry = viewModel::load)

            // A profile whose catalogue is empty would otherwise get a black screen
            // and no way to tell it apart from a failure.
            is HomeUiState.Loaded -> if (current.billboard == null && current.rails.isEmpty()) {
                Text(
                    text = "Nothing to watch here yet.",
                    color = Ash,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                // Standard Compose LazyColumn, not androidx.tv's TvLazyColumn —
                // tv-foundation 1.0.0 ships no lazy list components at all (removed
                // once focus handling landed in core Compose); see RailRow's own note.
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    current.billboard?.let { billboard ->
                        item(key = "hero") {
                            HeroSection(
                                title = billboard,
                                onPlay = { onTitleClick(billboard.slug) },
                                onMoreInfo = { onTitleClick(billboard.slug) },
                                playFocusRequester = heroFocusRequester,
                            )
                        }
                    }
                    items(current.rails, key = { it.id }) { rail ->
                        RailRow(rail = rail, onTitleClick = onTitleClick)
                    }
                }
            }
        }
    }
}

/**
 * The retry button explicitly takes focus. The pairing screen shipped without this
 * and its "Try again" button is unreachable by remote — the screen is a dead end.
 */
@Composable
private fun HomeError(message: String, onRetry: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Couldn't load home", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = Ash, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        Button(onClick = onRetry, modifier = Modifier.focusRequester(focusRequester)) {
            Text(text = "Try again")
        }
    }
}

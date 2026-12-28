package com.ott.tv.ui.home

import com.ott.tv.ui.components.StateMessage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
    onWatch: (kind: String, id: String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    // Home's entry stays alive under every screen opened from it; this is what brings Carry on
    // watching up to date on the way back. The resume during first composition is a no-op
    // (refresh() ignores calls until the first load has finished).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    // Opening on Play rather than the first rail card: focusing a card below the
    // hero would immediately scroll the hero off screen. Rails are one D-pad press
    // down from here.
    val heroFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val hasBillboard = (state as? HomeUiState.Loaded)?.billboard != null
    LaunchedEffect(hasBillboard) {
        if (hasBillboard) runCatching { heroFocusRequester.requestFocus() }
    }

    // Confirmed live (logcat + onGloballyPositioned): Compose's own "scroll the
    // focused node into view" fires *after* Play actually receives real window
    // focus, which lands ~0.3-0.6s after this composable's first frame (once the
    // window itself gains focus) -- well after Play's own LaunchedEffect above
    // already ran. That scroll has nothing to correct (Play is already fully
    // visible at scroll position zero) but fires anyway and permanently pushes
    // the hero's top off-screen. There's no reliable one-shot moment to correct
    // it from once and be done, so instead: hold the list pinned to the top for
    // as long as Play is the one actually focused, and stop the moment focus
    // moves elsewhere (e.g. the user presses down into the rails), so normal
    // scrolling is unaffected from then on.
    var isPlayFocused by remember { mutableStateOf(false) }
    LaunchedEffect(isPlayFocused) {
        if (isPlayFocused) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (index, offset) ->
                    if (index != 0 || offset != 0) listState.scrollToItem(0)
                }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is HomeUiState.Loading -> HomeSkeleton()

            is HomeUiState.Error -> StateMessage(
                title = "Couldn't load home",
                detail = current.message,
                action = "Try again",
                onAction = viewModel::load,
            )

            // A profile whose catalogue is empty would otherwise get a black screen
            // and no way to tell it apart from a failure.
            is HomeUiState.Loaded -> if (current.billboard == null && current.rails.isEmpty()) {
                StateMessage(
                    title = "Nothing to watch here yet",
                    detail = "Films and series appear here once they are published.",
                    action = "Refresh",
                    onAction = viewModel::load,
                )
            } else {
                // Standard Compose LazyColumn, not androidx.tv's TvLazyColumn —
                // tv-foundation 1.0.0 ships no lazy list components at all (removed
                // once focus handling landed in core Compose); see RailRow's own note.
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    current.billboard?.let { billboard ->
                        item(key = "hero") {
                            HeroSection(
                                title = billboard,
                                onPlay = {
                                    // Matches the web hero exactly: a movie has everything it
                                    // needs to play right here; a series needs the full detail
                                    // response to know which episode to resume, so it goes to
                                    // Detail instead (same destination as "More info").
                                    if (billboard.type == "MOVIE") {
                                        onWatch("movie", billboard.id)
                                    } else {
                                        onTitleClick(billboard.slug)
                                    }
                                },
                                onMoreInfo = { onTitleClick(billboard.slug) },
                                playFocusRequester = heroFocusRequester,
                                onPlayFocusChanged = { isPlayFocused = it },
                            )
                        }
                    }
                    items(current.rails, key = { it.id }) { rail ->
                        RailRow(rail = rail, onTitleClick = onTitleClick, onWatch = onWatch)
                    }
                }
            }
        }
    }
}

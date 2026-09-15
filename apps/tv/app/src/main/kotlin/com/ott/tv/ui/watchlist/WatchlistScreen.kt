package com.ott.tv.ui.watchlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.components.TitleGrid
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun WatchlistScreen(
    onTitleClick: (String) -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val firstItemFocusRequester = remember { FocusRequester() }

    // Same single-attempt-once-loaded pattern as BrowseScreen: the grid's first
    // item is guaranteed composed the moment there is at least one title.
    val loadedTitleCount = (state as? WatchlistUiState.Loaded)?.titles?.size ?: 0
    LaunchedEffect(loadedTitleCount > 0) {
        if (loadedTitleCount > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        Column(modifier = Modifier.padding(top = 32.dp, bottom = 16.dp)) {
            Text(
                text = "Watchlist",
                color = Bone,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = NavRailContentInset, bottom = 20.dp),
            )

            when (val current = state) {
                is WatchlistUiState.Loading -> WatchlistHint("Loading…")
                is WatchlistUiState.Error -> WatchlistHint(current.message)
                is WatchlistUiState.Loaded -> if (current.titles.isEmpty()) {
                    WatchlistHint("Nothing saved yet.")
                } else {
                    TitleGrid(
                        titles = current.titles,
                        onTitleClick = onTitleClick,
                        firstItemFocusRequester = firstItemFocusRequester,
                        modifier = Modifier.padding(start = NavRailContentInset, end = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchlistHint(text: String) {
    Text(
        text = text,
        color = Ash,
        fontSize = 14.sp,
        modifier = Modifier.padding(start = NavRailContentInset),
    )
}

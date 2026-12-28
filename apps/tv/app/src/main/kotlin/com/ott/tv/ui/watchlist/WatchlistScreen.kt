package com.ott.tv.ui.watchlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.browse.components.BrowseGrid
import com.ott.tv.ui.components.GridSkeleton
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.components.StateMessage
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

private val TYPE_FILTERS = listOf(null to "All", "MOVIE" to "Movies", "SERIES" to "Series")

@Composable
fun WatchlistScreen(
    onTitleClick: (String) -> Unit,
    onBrowse: () -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val firstItemFocusRequester = remember { FocusRequester() }
    var type by remember { mutableStateOf<String?>(null) }

    // Same single-attempt-once-loaded pattern as BrowseScreen: the grid's first
    // item is guaranteed composed the moment there is at least one title.
    val loadedTitleCount = (state as? WatchlistUiState.Loaded)?.titles?.size ?: 0
    LaunchedEffect(loadedTitleCount > 0) {
        if (loadedTitleCount > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is WatchlistUiState.Loading -> GridSkeleton(start = NavRailContentInset)
            is WatchlistUiState.Error -> StateMessage(
                title = "Couldn't load your watchlist",
                detail = current.message,
                action = "Try again",
                onAction = viewModel::load,
            )
            is WatchlistUiState.Loaded -> if (current.titles.isEmpty()) {
                StateMessage(
                    title = "Nothing saved yet",
                    detail = "Choose “+ Watchlist” on any title to keep it here.",
                    action = "Browse movies",
                    onAction = onBrowse,
                )
            } else {
                BrowseGrid(
                    items = current.titles.filter { type == null || it.type == type },
                    columns = 7,
                    onTitleClick = onTitleClick,
                    onNearEnd = {},
                    firstItemFocusRequester = firstItemFocusRequester,
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(text = "Watchlist", color = Bone, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = "${current.titles.size}", color = Ash, fontSize = 13.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TYPE_FILTERS.forEach { (value, label) ->
                                    Pill(text = label, selected = type == value, onClick = { type = value })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.ott.tv.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.browse.components.BrowseGrid
import com.ott.tv.ui.browse.components.FilterSheet
import com.ott.tv.ui.components.FocusRail
import com.ott.tv.ui.components.GridSkeleton
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.components.StateMessage
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

private const val GRID_COLUMNS = 7

val SORT_OPTIONS = listOf("recent" to "Newest", "title" to "Title", "year" to "Year")

@Composable
fun BrowseScreen(
    lockedType: String,
    screenTitle: String,
    onTitleClick: (String) -> Unit,
    viewModel: BrowseViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.initialize(lockedType) }
    val state by viewModel.uiState.collectAsState()

    val firstItemFocusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    var filtersOpen by remember { mutableStateOf(false) }

    val loaded = state as? BrowseUiState.Loaded
    LaunchedEffect((loaded?.items?.size ?: 0) > 0) {
        if ((loaded?.items?.size ?: 0) > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }
    LaunchedEffect(loaded?.genre, loaded?.language, loaded?.sort) { gridState.scrollToItem(0) }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is BrowseUiState.Loading -> GridSkeleton(start = NavRailContentInset)
            is BrowseUiState.Error -> StateMessage(
                title = "Couldn't load titles",
                detail = current.message,
                action = "Try again",
                onAction = viewModel::retry,
            )
            is BrowseUiState.Loaded -> {
                val noun = if (lockedType == "SERIES") "series" else "movies"
                val showcase = current.genre == null && current.language == null &&
                    current.sort == "recent" && current.items.isNotEmpty()

                BrowseGrid(
                    items = current.items,
                    columns = GRID_COLUMNS,
                    onTitleClick = onTitleClick,
                    onNearEnd = viewModel::loadMore,
                    firstItemFocusRequester = if (showcase) remember { FocusRequester() } else firstItemFocusRequester,
                    gridState = gridState,
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        BrowseHeader(
                            title = screenTitle,
                            state = current,
                            onFilters = { filtersOpen = true },
                            onLanguage = viewModel::setLanguage,
                        )
                    }
                    if (showcase) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "just-added") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionTitle("Just added")
                                FocusRail(
                                    titles = current.items.take(10),
                                    onTitleClick = onTitleClick,
                                    contentPadding = PaddingValues(0.dp),
                                    alwaysOpen = true,
                                    firstItemModifier = Modifier.focusRequester(firstItemFocusRequester),
                                )
                                SectionTitle("All $noun")
                            }
                        }
                    }
                    if (current.items.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
                            ) {
                                Text(text = "No titles match these filters", color = Bone, fontSize = 18.sp)
                                Pill(text = "Clear filters", onClick = viewModel::clearFilters)
                            }
                        }
                    }
                }

                if (filtersOpen) {
                    FilterSheet(
                        state = current,
                        noun = noun,
                        onGenre = viewModel::setGenre,
                        onLanguage = viewModel::setLanguage,
                        onSort = viewModel::setSort,
                        onClear = viewModel::clearFilters,
                        onDismiss = { filtersOpen = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseHeader(
    title: String,
    state: BrowseUiState.Loaded,
    onFilters: () -> Unit,
    onLanguage: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = title, color = Bone, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "%,d".format(state.total), color = Ash, fontSize = 13.sp)
            Spacer(modifier = Modifier.weight(1f))
            Pill(
                text = "Genre: " + (state.facets.genre.find { it.value == state.genre }?.label ?: "All"),
                onClick = onFilters,
            )
            Pill(
                text = "Sort: " + (SORT_OPTIONS.find { it.first == state.sort }?.second ?: "Newest"),
                onClick = onFilters,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 3.dp)) {
            item(key = "all") { Pill(text = "All", selected = state.language == null, onClick = { onLanguage(null) }) }
            val languages = shortlistLanguages(state.facets.language)
            items(languages.size, key = { languages[it].value }) { index ->
                val bucket = languages[index]
                Pill(
                    text = "${bucket.label}  ${"%,d".format(bucket.count)}",
                    selected = state.language == bucket.value,
                    onClick = { onLanguage(bucket.value) },
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, color = Bone, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
}

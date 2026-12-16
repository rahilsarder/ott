package com.ott.tv.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.ui.browse.components.BrowseGrid
import com.ott.tv.ui.browse.components.FilterBar
import com.ott.tv.ui.components.MenuRow
import com.ott.tv.ui.components.NavigableMenu
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

private const val GRID_COLUMNS = 5

private val SORT_OPTIONS = listOf("recent" to "Newest", "title" to "Title", "year" to "Year")

@Composable
fun BrowseScreen(
    lockedType: String,
    screenTitle: String,
    onTitleClick: (String) -> Unit,
    viewModel: BrowseViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.initialize(lockedType) }
    val state by viewModel.uiState.collectAsState()

    val genreFocusRequester = remember { FocusRequester() }
    val languageFocusRequester = remember { FocusRequester() }
    val sortFocusRequester = remember { FocusRequester() }
    val firstItemFocusRequester = remember { FocusRequester() }

    var genreMenuOpen by remember { mutableStateOf(false) }
    var languageMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }

    val loadedItemCount = (state as? BrowseUiState.Loaded)?.items?.size ?: 0
    LaunchedEffect(loadedItemCount > 0) {
        if (loadedItemCount > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        Column(modifier = Modifier.padding(top = 32.dp, bottom = 16.dp)) {
            Text(
                text = screenTitle,
                color = Bone,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = NavRailContentInset, bottom = 20.dp),
            )

            when (val current = state) {
                is BrowseUiState.Loading -> BrowseLoading()
                is BrowseUiState.Error -> BrowseError(message = current.message, onRetry = viewModel::retry)
                is BrowseUiState.Loaded -> {
                    FilterBar(
                        genreLabel = "Genre: " + (current.facets.genre.find { it.value == current.genre }?.label ?: "All"),
                        languageLabel = "Language: " + (current.facets.language.find { it.value == current.language }?.label ?: "All"),
                        sortLabel = "Sort: " + (SORT_OPTIONS.find { it.first == current.sort }?.second ?: "Newest"),
                        onGenreClick = { genreMenuOpen = true },
                        onLanguageClick = { languageMenuOpen = true },
                        onSortClick = { sortMenuOpen = true },
                        genreFocusRequester = genreFocusRequester,
                        languageFocusRequester = languageFocusRequester,
                        sortFocusRequester = sortFocusRequester,
                        modifier = Modifier.padding(start = NavRailContentInset, bottom = 24.dp),
                    )

                    if (current.items.isEmpty()) {
                        BrowseEmpty(onClearFilters = viewModel::clearFilters)
                    } else {
                        BrowseGrid(
                            items = current.items,
                            columns = GRID_COLUMNS,
                            onTitleClick = onTitleClick,
                            onNearEnd = viewModel::loadMore,
                            firstItemFocusRequester = firstItemFocusRequester,
                        )
                    }
                }
            }
        }

        if (genreMenuOpen) {
            val loaded = state as? BrowseUiState.Loaded
            val genres = loaded?.facets?.genre.orEmpty()
            val selectedIndex = genres.indexOfFirst { it.value == loaded?.genre }.let { if (it < 0) 0 else it + 1 }
            NavigableMenu(rowCount = genres.size + 1, selectedRowIndex = selectedIndex, onDismiss = { genreMenuOpen = false }) { requesterFor ->
                MenuRow(
                    label = "All",
                    selected = loaded?.genre == null,
                    onClick = {
                        viewModel.setGenre(null)
                        genreMenuOpen = false
                        runCatching { genreFocusRequester.requestFocus() }
                    },
                    modifier = requesterFor(0),
                )
                genres.forEachIndexed { index, bucket ->
                    MenuRow(
                        label = "${bucket.label} (${bucket.count})",
                        selected = loaded?.genre == bucket.value,
                        onClick = {
                            viewModel.setGenre(bucket.value)
                            genreMenuOpen = false
                            runCatching { genreFocusRequester.requestFocus() }
                        },
                        modifier = requesterFor(index + 1),
                    )
                }
            }
        }

        if (languageMenuOpen) {
            val loaded = state as? BrowseUiState.Loaded
            val languages = shortlistLanguages(loaded?.facets?.language.orEmpty())
            val selectedIndex = languages.indexOfFirst { it.value == loaded?.language }.let { if (it < 0) 0 else it + 1 }
            NavigableMenu(rowCount = languages.size + 1, selectedRowIndex = selectedIndex, onDismiss = { languageMenuOpen = false }) { requesterFor ->
                MenuRow(
                    label = "All",
                    selected = loaded?.language == null,
                    onClick = {
                        viewModel.setLanguage(null)
                        languageMenuOpen = false
                        runCatching { languageFocusRequester.requestFocus() }
                    },
                    modifier = requesterFor(0),
                )
                languages.forEachIndexed { index, bucket ->
                    MenuRow(
                        label = "${bucket.label} (${bucket.count})",
                        selected = loaded?.language == bucket.value,
                        onClick = {
                            viewModel.setLanguage(bucket.value)
                            languageMenuOpen = false
                            runCatching { languageFocusRequester.requestFocus() }
                        },
                        modifier = requesterFor(index + 1),
                    )
                }
            }
        }

        if (sortMenuOpen) {
            val loaded = state as? BrowseUiState.Loaded
            val selectedIndex = SORT_OPTIONS.indexOfFirst { it.first == loaded?.sort }.coerceAtLeast(0)
            NavigableMenu(rowCount = SORT_OPTIONS.size, selectedRowIndex = selectedIndex, onDismiss = { sortMenuOpen = false }) { requesterFor ->
                SORT_OPTIONS.forEachIndexed { index, (value, label) ->
                    MenuRow(
                        label = label,
                        selected = loaded?.sort == value,
                        onClick = {
                            viewModel.setSort(value)
                            sortMenuOpen = false
                            runCatching { sortFocusRequester.requestFocus() }
                        },
                        modifier = requesterFor(index),
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowseLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = "Loading…", color = Bone, fontSize = 16.sp)
    }
}

@Composable
private fun BrowseError(message: String, onRetry: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Couldn't load titles", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = Ash, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        Button(onClick = onRetry, modifier = Modifier.focusRequester(focusRequester)) {
            Text(text = "Try again")
        }
    }
}

@Composable
private fun BrowseEmpty(onClearFilters: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "No titles match these filters", color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Button(
            onClick = onClearFilters,
            modifier = Modifier.focusRequester(focusRequester).padding(top = 20.dp),
        ) {
            Text(text = "Clear filters")
        }
    }
}

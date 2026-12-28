package com.ott.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.browse.components.BrowseGrid
import com.ott.tv.ui.components.FocusCard
import com.ott.tv.ui.components.FocusRail
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.search.components.SearchKeyboard
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night

private const val COLUMNS = 4
private val TYPE_FILTERS = listOf(null to "All", "MOVIE" to "Movies", "SERIES" to "Series")

@Composable
fun SearchScreen(
    onTitleClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
    idleViewModel: SearchIdleViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val idle by idleViewModel.state.collectAsState()
    var type by remember { mutableStateOf<String?>(null) }

    val firstKeyFocusRequester = remember { FocusRequester() }
    var keyboardHasFocus by remember { mutableStateOf(false) }

    // A keyed lazy grid keeps its first visible item on screen when its data changes. Typing
    // "mo" puts "Mo" on top; at "money" it is near the end of the list, so the grid scrolled
    // down to follow it and the best matches ended up above the viewport. Each new set of
    // results is therefore sent back to the top, unless the viewer has already moved into the
    // grid: then their position is theirs, and resetting it would scroll their focused card
    // out of view.
    val gridState = rememberLazyGridState()
    var gridHasFocus by remember { mutableStateOf(false) }
    val resultTitles = (state as? SearchUiState.Results)?.titles
    LaunchedEffect(resultTitles) {
        if (!gridHasFocus) gridState.scrollToItem(0)
    }

    // Verified against onFocusChanged and retried per frame, not trusted to a single call:
    // requestFocus() reports success without focus actually landing. Without this the screen
    // opens with nothing focused, the nav rail keeps focus, and the drawer never collapses.
    LaunchedEffect(Unit) {
        repeat(60) {
            if (keyboardHasFocus) return@LaunchedEffect
            runCatching { firstKeyFocusRequester.requestFocus() }
            withFrameNanos { }
        }
    }

    val openResult: (String) -> Unit = { slug ->
        idleViewModel.remember(query)
        onTitleClick(slug)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(start = NavRailContentInset),
    ) {
        Column(
            // hasFocus, not isFocused: this sits outside the keys' own Surfaces, so it
            // reports focus on any descendant rather than on itself.
            modifier = Modifier.padding(top = 32.dp).onFocusChanged { keyboardHasFocus = it.hasFocus },
        ) {
            QueryDisplay(query = query)
            Spacer(modifier = Modifier.height(20.dp))
            SearchKeyboard(
                onKey = viewModel::append,
                onSpace = viewModel::space,
                onBackspace = viewModel::backspace,
                firstKeyFocusRequester = firstKeyFocusRequester,
            )
        }

        Spacer(modifier = Modifier.width(28.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .onFocusChanged { gridHasFocus = it.hasFocus },
        ) {
            // Safe to swap freely between these: while the viewer is typing, focus is on a
            // key, so nothing in here can have focus pulled out from under it.
            when (val current = state) {
                is SearchUiState.Idle -> {
                    val language = idle.language
                    ResultsGrid(
                        titles = if (language != null) idle.languageTitles else idle.trending,
                        onTitleClick = onTitleClick,
                    ) {
                        fullRow("recent") {
                            if (idle.recent.isNotEmpty()) {
                                Section("Recent searches") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(3.dp)) {
                                        items(idle.recent.size) { index ->
                                            Pill(text = idle.recent[index], onClick = { viewModel.setText(idle.recent[index]) })
                                        }
                                    }
                                }
                            }
                        }
                        fullRow("languages") {
                            if (idle.languages.isNotEmpty()) {
                                Section("By language") {
                                    idle.languages.chunked(4).forEach { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            row.forEach { bucket ->
                                                FocusCard(onClick = { idleViewModel.openLanguage(bucket) }, modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                        Text(text = bucket.label, color = Bone, fontSize = 14.sp, maxLines = 1)
                                                        Text(text = "%,d movies".format(bucket.count), color = Ash, fontSize = 10.sp, maxLines = 1)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        fullRow("heading") {
                            SectionTitle(if (language != null) "${language.label} movies" else "Trending now")
                        }
                    }
                }
                is SearchUiState.Error -> Hint(current.message)
                is SearchUiState.Results -> {
                    val titles = current.titles.filter { type == null || it.type == type }
                    when {
                        current.titles.isEmpty() && current.isSearching -> Hint("Searching…")
                        current.titles.isEmpty() -> Hint("No results for “${current.query}”. Try fewer letters.")
                        else -> ResultsGrid(titles = titles.drop(5), onTitleClick = openResult, state = gridState) {
                            fullRow("types") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(3.dp)) {
                                    TYPE_FILTERS.forEach { (value, label) ->
                                        Pill(text = label, selected = type == value, onClick = { type = value })
                                    }
                                }
                            }
                            fullRow("top") {
                                if (titles.isEmpty()) {
                                    Hint("Nothing of this type for “${current.query}”.")
                                } else {
                                    Section("Top results") {
                                        FocusRail(
                                            titles = titles.take(5),
                                            onTitleClick = openResult,
                                            contentPadding = PaddingValues(3.dp),
                                            alwaysOpen = true,
                                        )
                                    }
                                }
                            }
                            fullRow("more") { if (titles.size > 5) SectionTitle("More titles") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultsGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    state: androidx.compose.foundation.lazy.grid.LazyGridState = rememberLazyGridState(),
    header: LazyGridScope.() -> Unit,
) {
    BrowseGrid(
        items = titles,
        columns = COLUMNS,
        onTitleClick = onTitleClick,
        onNearEnd = {},
        firstItemFocusRequester = remember { FocusRequester() },
        gridState = state,
        contentPadding = PaddingValues(top = 32.dp, end = 48.dp, bottom = 48.dp),
        header = header,
    )
}

private fun LazyGridScope.fullRow(key: String, content: @Composable () -> Unit) =
    item(span = { GridItemSpan(maxLineSpan) }, key = key) { content() }

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        content()
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, color = Bone, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
}

/** Not focusable: the viewer edits this through the keys, never by landing on it. */
@Composable
private fun QueryDisplay(query: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.width(294.dp)) {
        Text(
            text = query.ifEmpty { "Search films and series" },
            color = if (query.isEmpty()) Ash else Bone,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Brass))
    }
}

@Composable
private fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(text = text, color = Ash, fontSize = 14.sp, modifier = modifier.padding(top = 36.dp))
}

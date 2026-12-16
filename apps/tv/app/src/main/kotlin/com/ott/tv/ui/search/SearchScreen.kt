package com.ott.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.search.components.SearchKeyboard
import com.ott.tv.ui.components.TitleGrid
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night

@Composable
fun SearchScreen(
    onTitleClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val state by viewModel.uiState.collectAsState()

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(top = 32.dp, bottom = 16.dp),
    ) {
        Text(
            text = "Search",
            color = Bone,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = NavRailContentInset, bottom = 20.dp),
        )

        Row(modifier = Modifier.fillMaxSize().padding(start = NavRailContentInset, end = 48.dp)) {
            Column(
                // hasFocus, not isFocused: this sits outside the keys' own Surfaces, so it
                // reports focus on any descendant rather than on itself.
                modifier = Modifier.onFocusChanged { keyboardHasFocus = it.hasFocus },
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

            Spacer(modifier = Modifier.width(32.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onFocusChanged { gridHasFocus = it.hasFocus },
            ) {
                // Safe to swap freely between these: while the viewer is typing, focus is on a
                // key, so nothing in here can have focus pulled out from under it.
                when (val current = state) {
                    is SearchUiState.Idle -> Hint("Type at least two characters.")
                    is SearchUiState.Error -> Hint(current.message)
                    is SearchUiState.Results -> when {
                        current.titles.isNotEmpty() ->
                            TitleGrid(titles = current.titles, onTitleClick = onTitleClick, state = gridState)
                        current.isSearching -> Hint("Searching…")
                        else -> Hint("No results for \"${current.query}\".")
                    }
                }
            }
        }
    }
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
    Text(text = text, color = Ash, fontSize = 14.sp, modifier = modifier)
}

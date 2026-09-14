package com.ott.tv.ui.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard
import com.ott.tv.ui.nav.NavRailContentInset

/** How many rows from the end to trigger loading the next page — early enough that new items
 *  are usually already on screen by the time the user could reach them. */
private const val LOAD_MORE_ROW_THRESHOLD = 2

/** This app's first grid. Confirmed live, twice now (the Player's control row and its
 *  Subtitle/Speed menus), that Compose's default directional focus search breaks under
 *  tv-material3's focus-scale animations — so rather than try default search here and debug it
 *  live again, the grid drives its own explicit 2D index-tracked navigation from the start:
 *  track which flat index is focused, compute the target index for each direction, and call
 *  requestFocus() on it directly inside a single onPreviewKeyEvent on the grid's own container
 *  (a strict ancestor of every cell, so tunneling always reaches it before any cell's internal
 *  focus handling gets a chance). */
@Composable
fun BrowseGrid(
    items: List<TitleCard>,
    columns: Int,
    onTitleClick: (String) -> Unit,
    onNearEnd: () -> Unit,
    upFocusRequester: FocusRequester,
    firstItemFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val itemFocusRequesters = remember(items.size) {
        List(items.size) { index -> if (index == 0) firstItemFocusRequester else FocusRequester() }
    }
    var focusedIndex by remember { mutableStateOf(0) }

    LaunchedEffect(focusedIndex, items.size) {
        if (items.isNotEmpty() && focusedIndex >= items.size - columns * LOAD_MORE_ROW_THRESHOLD) {
            onNearEnd()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp, top = 8.dp, bottom = 48.dp),
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val isAtRowEnd = focusedIndex % columns == columns - 1 || focusedIndex == items.lastIndex
            val isAtRowStart = focusedIndex % columns == 0
            when (event.key) {
                Key.DirectionRight -> {
                    if (isAtRowEnd) return@onPreviewKeyEvent true
                    moveFocus(itemFocusRequesters, focusedIndex + 1) { focusedIndex = it }
                }
                Key.DirectionLeft -> {
                    if (isAtRowStart) return@onPreviewKeyEvent true
                    moveFocus(itemFocusRequesters, focusedIndex - 1) { focusedIndex = it }
                }
                Key.DirectionDown -> moveFocus(itemFocusRequesters, focusedIndex + columns) { focusedIndex = it }
                Key.DirectionUp -> {
                    val targetIndex = focusedIndex - columns
                    if (targetIndex < 0) {
                        runCatching { upFocusRequester.requestFocus() }
                        true
                    } else {
                        moveFocus(itemFocusRequesters, targetIndex) { focusedIndex = it }
                    }
                }
                else -> false
            }
        },
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            PosterCard(
                title = item,
                onClick = { onTitleClick(item.slug) },
                modifier = Modifier
                    .focusRequester(itemFocusRequesters[index])
                    .onFocusChanged { if (it.isFocused) focusedIndex = index },
            )
        }
    }
}

private fun moveFocus(requesters: List<FocusRequester>, targetIndex: Int, onMoved: (Int) -> Unit): Boolean =
    requesters.getOrNull(targetIndex)?.let {
        onMoved(targetIndex)
        it.requestFocus()
        true
    } ?: false

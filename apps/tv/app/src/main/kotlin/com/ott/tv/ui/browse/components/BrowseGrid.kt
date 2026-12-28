package com.ott.tv.ui.browse.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard
import com.ott.tv.ui.nav.NavRailContentInset
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/** How many rows from the end to start loading the next page. */
private const val LOAD_MORE_ROW_THRESHOLD = 2

/**
 * Focus is left to Compose's own directional search here. An earlier version drove focus
 * manually with one FocusRequester per item, which cannot work in a lazy container: the grid
 * composes only a window, so requesting focus on an off-window index throws
 * ("FocusRequester is not initialized"), focus stalls a few rows in, and paging — which was
 * keyed off the focused index — stops with it. Built-in search handles scrolling, composition
 * and bring-into-view for exactly this case.
 */
@Composable
fun BrowseGrid(
    items: List<TitleCard>,
    columns: Int,
    onTitleClick: (String) -> Unit,
    onNearEnd: () -> Unit,
    firstItemFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    contentPadding: PaddingValues = PaddingValues(start = NavRailContentInset, end = 48.dp, top = 8.dp, bottom = 48.dp),
    header: LazyGridScope.() -> Unit = {},
) {
    // Driven off what the grid has actually laid out, never off which item has focus: a stalled
    // focus index silently stops paging forever, whereas layoutInfo always reflects reality.
    LaunchedEffect(gridState, items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { lastVisibleIndex ->
                if (items.isNotEmpty() &&
                    lastVisibleIndex >= items.lastIndex - columns * LOAD_MORE_ROW_THRESHOLD
                ) {
                    onNearEnd()
                }
            }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = contentPadding,
        modifier = modifier,
    ) {
        header()
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            PosterCard(
                title = item,
                onClick = { onTitleClick(item.slug) },
                // Only item 0 carries a requester, for the screen's initial focus. It is the one
                // index guaranteed composed at first load; deeper indices are not (see the
                // composable's own doc comment above).
                modifier = Modifier.fillMaxWidth().then(
                    if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                ),
            )
        }
    }
}

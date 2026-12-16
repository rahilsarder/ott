package com.ott.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard

/** Room for a focused card's 1.08x scale to grow upward without being clipped by the grid. */
private val GridTopPadding = 16.dp

/**
 * A flat, non-paginated grid of title posters — for a screen with one capped page
 * of results (Search, Watchlist), as opposed to BrowseGrid's paginated one. Shared
 * between the two rather than duplicated: same three columns, same PosterCard, same
 * lack of a load-more callback.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TitleGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Search leaves this null: its keyboard holds initial focus, not the grid.
    // Watchlist passes one: its grid is the only focusable content on screen.
    firstItemFocusRequester: FocusRequester? = null,
    // Search hoists this so it can scroll back to the top when a new set of results arrives.
    state: LazyGridState = rememberLazyGridState(),
) {
    // On TV, Compose's default scroll-into-view (PivotBringIntoViewSpec) holds the focused row
    // ~30% down the viewport, leaving the row above cut in half on every press. This lines the
    // focused row's top up with the grid's top instead, keeping GridTopPadding as a gap.
    val topGapPx = with(LocalDensity.current) { GridTopPadding.toPx() }
    val topAligned = remember(topGapPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                offset - topGapPx
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides topAligned) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            state = state,
            contentPadding = PaddingValues(top = GridTopPadding, bottom = 48.dp),
            modifier = modifier,
        ) {
            itemsIndexed(titles, key = { _, title -> title.id }) { index, title ->
                PosterCard(
                    title = title,
                    onClick = { onTitleClick(title.slug) },
                    modifier = if (index == 0 && firstItemFocusRequester != null) {
                        Modifier.focusRequester(firstItemFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}

package com.ott.tv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard

/**
 * A flat, non-paginated grid of title posters — for a screen with one capped page
 * of results (Search, Watchlist), as opposed to BrowseGrid's paginated one. Shared
 * between the two rather than duplicated: same three columns, same PosterCard, same
 * lack of a load-more callback.
 */
@Composable
fun TitleGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Search leaves this null: its keyboard holds initial focus, not the grid.
    // Watchlist passes one: its grid is the only focusable content on screen.
    firstItemFocusRequester: FocusRequester? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(bottom = 48.dp),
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

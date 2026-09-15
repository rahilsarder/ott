package com.ott.tv.ui.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard

@Composable
fun SearchResultsGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(bottom = 48.dp),
        modifier = modifier,
    ) {
        items(titles, key = { it.id }) { title ->
            PosterCard(title = title, onClick = { onTitleClick(title.slug) })
        }
    }
}

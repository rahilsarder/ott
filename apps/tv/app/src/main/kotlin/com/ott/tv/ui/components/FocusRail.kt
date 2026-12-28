package com.ott.tv.ui.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night

private val SliceHeight = 200.dp
private val ClosedWidth = SliceHeight * 2 / 3
private val OpenWidth = 360.dp

/**
 * A row of posters where the one under the remote opens into its artwork and story.
 * With [alwaysOpen] the last focused slice stays open after the remote leaves the row
 * (a showcase such as "Just added"); without it the row rests as plain posters.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusRail(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    alwaysOpen: Boolean = false,
    firstItemModifier: Modifier = Modifier,
) {
    var openIndex by remember { mutableIntStateOf(0) }
    var rowFocused by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // The row scrolls by item index, not by the focused card's bounds: those are measured while
    // the previous slice is still wide, and would leave the new one half off screen.
    LaunchedEffect(openIndex) { listState.animateScrollToItem(openIndex) }
    val noBringIntoView = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides noBringIntoView) {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = contentPadding,
            modifier = modifier.onFocusChanged { rowFocused = it.hasFocus }.focusGroup(),
        ) {
            itemsIndexed(titles, key = { _, title -> title.id }) { index, title ->
                Slice(
                    title = title,
                    open = index == openIndex && (alwaysOpen || rowFocused),
                    onClick = { onTitleClick(title.slug) },
                    modifier = (if (index == 0) firstItemModifier else Modifier)
                        .onFocusChanged { if (it.hasFocus) openIndex = index },
                )
            }
        }
    }
}

@Composable
private fun Slice(title: TitleCard, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val width: Dp by animateDpAsState(if (open) OpenWidth else ClosedWidth, label = "slice")

    FocusCard(onClick = onClick, modifier = modifier.width(width).height(SliceHeight)) {
        AsyncImage(
            model = if (open) title.backdropUrl ?: title.posterUrl else title.posterUrl ?: title.backdropUrl,
            contentDescription = title.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (open) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Night.copy(alpha = 0.92f), Night)))
                    .padding(start = 14.dp, end = 14.dp, top = 36.dp, bottom = 12.dp),
            ) {
                Text(text = titleFacts(title), color = BrassHot, fontSize = 11.sp, maxLines = 1)
                Text(text = title.name, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (title.synopsis.isNotBlank()) {
                    Text(text = title.synopsis, color = Ash, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        } else if (title.posterUrl == null && title.backdropUrl == null) {
            Box(modifier = Modifier.padding(8.dp)) { Text(text = title.name, color = Ash, fontSize = 11.sp) }
        }
    }
}

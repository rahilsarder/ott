package com.ott.tv.ui.home.components

import com.ott.tv.ui.components.Pill
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/**
 * Static by design — the web hero's YouTube trailer has no Android TV equivalent.
 * Kept self-contained so a preview can be added later without reworking Home.
 */
@Composable
fun HeroSection(
    title: TitleCard,
    onPlay: () -> Unit,
    onMoreInfo: () -> Unit,
    modifier: Modifier = Modifier,
    /** Home drives initial focus here, so the screen opens with Play selected. */
    playFocusRequester: FocusRequester? = null,
    /** Lets Home correct an unwanted auto-scroll for as long as Play holds focus
     *  (see the call site for why this is needed). */
    onPlayFocusChanged: (Boolean) -> Unit = {},
) {
    val facts = listOfNotNull(
        title.rating?.replace('_', '-'),
        title.year?.toString(),
        title.genres.take(2).joinToString(" · ") { it.name }.takeIf { it.isNotBlank() },
    )

    // heightIn(min), not a fixed height: a fixed 360.dp box clipped/overflowed
    // whenever a title's synopsis or facts needed more vertical room than that —
    // seen live as the wordmark and text rendering cut off above the screen's
    // top edge. Letting the box grow with its own content makes it correct for
    // every title's synopsis length rather than tuned to one example.
    Box(modifier = modifier.fillMaxWidth().heightIn(min = 340.dp).background(Night3)) {
        // matchParentSize, not fillMaxSize: the Box's own height now comes from
        // the text Column below (via heightIn(min=...) above), and a LazyColumn
        // item's incoming height constraint is unbounded — fillMaxSize on a
        // sized-by-content Box would try to fill that infinity. matchParentSize
        // instead just adopts whatever height the Column content ends up needing.
        AsyncImage(
            model = title.backdropUrl ?: title.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(listOf(Night, Night.copy(alpha = 0.6f), Color.Transparent))),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Night)),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                // Same leading inset as RailRow — the collapsed nav rail overlays this
                // screen edge permanently, not just while a rail is scrolled to it.
                .padding(start = NavRailContentInset, bottom = 28.dp)
                .width(520.dp),
        ) {
            // A title's own wordmark when it has one, its name otherwise — same rule
            // as the web hero.
            if (title.logoUrl != null) {
                AsyncImage(
                    model = title.logoUrl,
                    contentDescription = title.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier.height(72.dp),
                )
            } else {
                Text(
                    text = title.name,
                    color = Bone,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (facts.isNotEmpty()) {
                Text(text = facts.joinToString("  ·  "), color = Bone, fontSize = 13.sp)
            }
            if (title.synopsis.isNotBlank()) {
                Text(
                    text = title.synopsis,
                    color = Ash,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill(
                    text = "▶  Play",
                    onClick = onPlay,
                    modifier = (
                        if (playFocusRequester != null) {
                            Modifier.focusRequester(playFocusRequester)
                        } else {
                            Modifier
                        }
                        ).onFocusChanged { onPlayFocusChanged(it.isFocused) },
                )
                Pill(text = "More info", onClick = onMoreInfo)
            }
        }
    }
}

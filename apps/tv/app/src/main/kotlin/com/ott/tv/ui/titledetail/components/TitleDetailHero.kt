package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.titledetail.resolutionLabel
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/**
 * Whether the big Play button has anything to do. `resume` alone under-reports:
 * the API only sets it for a movie once the viewer has in-progress watch history
 * (packages/shared/src/catalog.ts's pickResume), so a never-started but fully
 * playable movie would otherwise never get a Play button at all. Mirrors the
 * `playHref` fallback in apps/web/src/app/title/[slug]/page.tsx. Series don't
 * need the fallback: the API sets `resume` as soon as any episode has a stream.
 */
internal val TitleDetail.isPlayable: Boolean
    get() = resume != null || (type == "MOVIE" && streamPath != null)

/**
 * Detail's own hero — distinct from Home's HeroSection because the facts row and
 * button set differ (season count instead of duration for series; a Watchlist
 * toggle instead of "More info", since we're already on the info screen). Reuses
 * the same heightIn(min)/matchParentSize/NavRailContentInset fixes verbatim.
 */
@Composable
fun TitleDetailHero(
    detail: TitleDetail,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    playFocusRequester: FocusRequester,
    watchlistFocusRequester: FocusRequester,
    onPlayFocusChanged: (Boolean) -> Unit = {},
    onWatchlistFocusChanged: (Boolean) -> Unit = {},
) {
    val facts = listOfNotNull(
        detail.rating?.replace('_', '-'),
        detail.year?.toString(),
        if (detail.type == "SERIES") {
            detail.seasons.size.takeIf { it > 0 }?.let { count -> "$count season${if (count != 1) "s" else ""}" }
        } else {
            detail.durationSec?.let { "${it / 60} min" }
        },
        detail.genres.take(2).joinToString(" · ") { it.name }.takeIf { it.isNotBlank() },
    )

    // Movies only: a series' detail response carries no stream path.
    val resolution = if (detail.type == "MOVIE") resolutionLabel(detail.streamPath) else null

    Box(modifier = modifier.fillMaxWidth().heightIn(min = 360.dp).background(Night3)) {
        AsyncImage(
            model = detail.backdropUrl ?: detail.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(listOf(Night, Night.copy(alpha = 0.1f)))),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = NavRailContentInset, bottom = 28.dp)
                .width(520.dp),
        ) {
            if (detail.logoUrl != null) {
                AsyncImage(
                    model = detail.logoUrl,
                    contentDescription = detail.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier.height(72.dp),
                )
            } else {
                Text(
                    text = detail.name,
                    color = Bone,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (facts.isNotEmpty() || resolution != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (facts.isNotEmpty()) {
                        Text(text = facts.joinToString("  ·  "), color = Ash, fontSize = 13.sp)
                    }
                    resolution?.let { ResolutionBadge(label = it) }
                }
            }
            if (detail.synopsis.isNotBlank()) {
                Text(
                    text = detail.synopsis,
                    color = Ash,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (detail.isPlayable) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier
                            .focusRequester(playFocusRequester)
                            .onFocusChanged { onPlayFocusChanged(it.isFocused) },
                    ) { Text(text = detail.resume?.label ?: "Play") }
                }
                Button(
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .focusRequester(watchlistFocusRequester)
                        .onFocusChanged { onWatchlistFocusChanged(it.isFocused) },
                ) { Text(text = if (detail.inWatchlist) "✓ In List" else "+ Watchlist") }
            }
        }
    }
}

/** A small outlined chip. 4K gets the brass accent; everything else stays quiet. */
@Composable
private fun ResolutionBadge(label: String) {
    val tint = if (label == "4K") Brass else Ash
    Text(
        text = label,
        color = if (label == "4K") Brass else Bone,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .border(1.dp, tint, RoundedCornerShape(3.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

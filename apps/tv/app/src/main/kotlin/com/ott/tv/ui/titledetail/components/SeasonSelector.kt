package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.data.model.SeasonSummary
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/** Surface, not plain clickable() — confirmed live that a plain clickable() chip
 *  here broke D-pad focus search from the hero's button row (a bare DPAD_DOWN
 *  press with nothing else focused went unhandled all the way out to the Mi
 *  Box's launcher instead of moving focus down into this row). Surface is the
 *  TV-native focusable/clickable wrapper already proven throughout this app
 *  (PosterCard, ContinueCard, EpisodeCard) — background/border are still driven
 *  manually via Modifier, exactly as those three already do; only the click/focus
 *  plumbing itself comes from Surface. */
@Composable
fun SeasonSelector(
    seasons: List<SeasonSummary>,
    selectedSeasonId: String,
    onSeasonSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
        modifier = modifier,
    ) {
        items(seasons, key = { it.id }) { season ->
            val selected = season.id == selectedSeasonId
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()

            Surface(
                onClick = { onSeasonSelected(season.id) },
                interactionSource = interactionSource,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Brass else Night3)
                    .border(2.dp, if (focused) BrassHot else Color.Transparent, RoundedCornerShape(20.dp)),
            ) {
                Text(
                    text = "Season ${season.number}",
                    color = if (selected) Night else Bone,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

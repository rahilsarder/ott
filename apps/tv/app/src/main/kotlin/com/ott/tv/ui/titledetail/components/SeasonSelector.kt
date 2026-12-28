package com.ott.tv.ui.titledetail.components

import com.ott.tv.ui.components.Pill
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.data.model.SeasonSummary
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/** Pills, not plain clickable chips: a bare clickable() here broke D-pad focus search from the
 *  hero's buttons down into this row (confirmed on the Mi Box). */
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
            Pill(
                text = "Season ${season.number}",
                selected = season.id == selectedSeasonId,
                onClick = { onSeasonSelected(season.id) },
            )
        }
    }
}

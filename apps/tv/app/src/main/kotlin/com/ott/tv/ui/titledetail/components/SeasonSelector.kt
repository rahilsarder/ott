package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.tv.material3.Text
import com.ott.tv.data.model.SeasonSummary
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/** Plain clickable() chips, not Surface — Surface's exact color-override API isn't
 *  needed here since focus/selected color is driven manually either way, and
 *  clickable() already gets D-pad focus and Enter-to-select for free. */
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

            Text(
                text = "Season ${season.number}",
                color = if (selected) Night else Bone,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Brass else Night3)
                    .border(2.dp, if (focused) BrassHot else Color.Transparent, RoundedCornerShape(20.dp))
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSeasonSelected(season.id)
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

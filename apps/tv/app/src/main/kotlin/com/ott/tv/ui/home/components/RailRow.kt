package com.ott.tv.ui.home.components

import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.components.FocusRail
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.data.model.Rail
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.AshDim
import com.ott.tv.ui.theme.Bone

@Composable
fun RailRow(
    rail: Rail,
    onTitleClick: (String) -> Unit,
    onWatch: (kind: String, id: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = NavRailContentInset, bottom = 10.dp),
        ) {
            Text(text = rail.title, color = Bone, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            rail.meta?.let { Text(text = it, color = Ash, fontSize = 11.sp) }
        }

        val inset = PaddingValues(start = NavRailContentInset, end = 48.dp)
        // Title shelves are focus rails; resume and channel shelves keep their 16:9 cards.
        val titles = rail.titles
        if (titles != null) {
            FocusRail(titles = titles, onTitleClick = onTitleClick, contentPadding = inset)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = inset) {
                rail.continueItems?.let { items ->
                    items(items, key = { "${it.kind}:${it.id}" }) { item ->
                        ContinueCard(item = item, onClick = { onWatch(item.kind, item.id) })
                    }
                }
                rail.channels?.let { channels ->
                    items(channels, key = { it.id }) { channel ->
                        ChannelCard(channel = channel, onClick = { onWatch("channel", channel.id) })
                    }
                }
            }
        }
    }
}

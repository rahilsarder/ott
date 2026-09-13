package com.ott.tv.ui.home.components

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
fun RailRow(rail: Rail, onTitleClick: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = NavRailContentInset, bottom = 10.dp),
        ) {
            Text(text = rail.title, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            rail.meta?.let { Text(text = it.uppercase(), color = AshDim, fontSize = 11.sp) }
        }

        // androidx.tv's TvLazyRow was removed in tv-foundation 1.0.0 (the artifact
        // ships no lazy lists at all) — focus handling now lives in core Compose,
        // so the standard LazyRow is the supported choice on TV.
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
        ) {
            rail.continueItems?.let { items ->
                items(items, key = { "${it.kind}:${it.id}" }) { item ->
                    ContinueCard(item = item, onClick = { onTitleClick(item.title.slug) })
                }
            }
            rail.channels?.let { channels ->
                items(channels, key = { it.id }) { channel ->
                    ChannelCard(channel = channel, onClick = { })
                }
            }
            rail.titles?.let { titles ->
                items(titles, key = { it.id }) { title ->
                    PosterCard(title = title, onClick = { onTitleClick(title.slug) })
                }
            }
        }
    }
}

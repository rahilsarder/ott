package com.ott.tv.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.Channel
import com.ott.tv.ui.components.GridSkeleton
import com.ott.tv.ui.components.PanelShape
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.components.StateMessage
import com.ott.tv.ui.components.autoFocus
import com.ott.tv.ui.home.components.ChannelCard
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2

@Composable
fun LiveScreen(onWatch: (String) -> Unit, viewModel: ChannelsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    var category by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            ChannelsUiState.Loading -> GridSkeleton(start = NavRailContentInset)
            ChannelsUiState.Error -> StateMessage(
                title = "Couldn't load channels",
                detail = "Check the box's internet connection.",
                action = "Try again",
                onAction = viewModel::load,
            )
            is ChannelsUiState.Loaded -> if (current.channels.isEmpty()) {
                StateMessage(title = "No channels yet", action = "Refresh", onAction = viewModel::load)
            } else {
                val categories = current.channels.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
                val shown = current.channels.filter { category == null || it.category == category }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp, top = 24.dp, bottom = 48.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(text = "Live TV", color = Bone, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = "${current.channels.size}", color = Ash, fontSize = 13.sp)
                            }
                            shown.firstOrNull()?.let { Featured(it, onWatch) }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(3.dp)) {
                                item { Pill(text = "All", selected = category == null, onClick = { category = null }) }
                                items(categories.size) { index ->
                                    val name = categories[index]
                                    Pill(text = name, selected = category == name, onClick = { category = name })
                                }
                            }
                        }
                    }
                    items(shown, key = { it.id }) { channel ->
                        ChannelCard(channel = channel, onClick = { onWatch(channel.id) }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun Featured(channel: Channel, onWatch: (String) -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().height(170.dp).clip(PanelShape).background(Night2)) {
        AsyncImage(
            model = channel.logoUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.CenterEnd).padding(20.dp).height(130.dp),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
        ) {
            Text(text = listOf("● On air", channel.category).filter { it.isNotBlank() }.joinToString("  ·  "), color = BrassHot, fontSize = 12.sp)
            Text(text = channel.name, color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            channel.now?.let { Text(text = it.title, color = Ash, fontSize = 12.sp) }
            Pill(text = "▶  Watch", onClick = { onWatch(channel.id) }, modifier = Modifier.autoFocus())
        }
    }
}

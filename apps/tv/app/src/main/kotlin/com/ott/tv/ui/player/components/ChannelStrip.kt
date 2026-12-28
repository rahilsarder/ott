package com.ott.tv.ui.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.ott.tv.ui.components.autoFocus
import com.ott.tv.ui.components.glass
import com.ott.tv.ui.home.components.ChannelCard
import com.ott.tv.ui.live.ChannelsUiState
import com.ott.tv.ui.live.ChannelsViewModel

/** Channels along the bottom of a live stream; OK switches without leaving the player. */
@Composable
fun ChannelStrip(
    currentChannelId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: ChannelsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val channels = (state as? ChannelsUiState.Loaded)?.channels ?: return
    val current = channels.indexOfFirst { it.id == currentChannelId }.coerceAtLeast(0)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 14.dp), contentAlignment = Alignment.BottomCenter) {
            LazyRow(
                state = rememberLazyListState(initialFirstVisibleItemIndex = current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.fillMaxWidth().glass(),
            ) {
                items(channels, key = { it.id }) { channel ->
                    ChannelCard(
                        channel = channel,
                        onClick = { if (channel.id == currentChannelId) onDismiss() else onSelect(channel.id) },
                        modifier = Modifier.autoFocus(channel.id == channels[current].id),
                    )
                }
            }
        }
    }
}

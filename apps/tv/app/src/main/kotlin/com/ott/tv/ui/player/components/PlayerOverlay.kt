package com.ott.tv.ui.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.data.model.PlaybackSession
import com.ott.tv.data.model.PlaybackTrack
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night2
import com.ott.tv.ui.theme.Night3

/** The whole visible control layer over the video surface — title, transport controls,
 *  progress, subtitle menu, and the next-episode prompt. Purely driven by the state and
 *  callbacks it's given; PlayerScreen owns all the ExoPlayer calls behind those callbacks. */
@Composable
fun PlayerOverlay(
    session: PlaybackSession,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    showNextEpisode: Boolean,
    subtitleTracks: List<PlaybackTrack>,
    selectedSubtitleIndex: Int?,
    playPauseFocusRequester: FocusRequester,
    onPlayPause: () -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onPlayNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var subtitleMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(48.dp)) {
            Text(text = session.title, color = Bone, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            session.subtitle?.let { Text(text = it, color = Ash, fontSize = 14.sp) }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProgressBar(positionMs = positionMs, durationMs = durationMs, modifier = Modifier.fillMaxWidth())
            Button(onClick = onPlayPause, modifier = Modifier.focusRequester(playPauseFocusRequester)) {
                Text(text = if (isPlaying) "Pause" else "Play")
            }
            if (subtitleTracks.isNotEmpty()) {
                Button(onClick = { subtitleMenuOpen = true }) {
                    Text(text = "Subtitles")
                }
            }
        }

        if (subtitleMenuOpen) {
            SubtitleMenu(
                tracks = subtitleTracks,
                selectedIndex = selectedSubtitleIndex,
                onSelect = { index ->
                    onSelectSubtitle(index)
                    subtitleMenuOpen = false
                },
                onDismiss = { subtitleMenuOpen = false },
            )
        }

        if (showNextEpisode) {
            Surface(
                onClick = onPlayNextEpisode,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Night2),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Up next", color = Ash, fontSize = 12.sp)
                    Text(text = "Play next episode", color = Bone, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ProgressBar(positionMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Box(modifier = modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Night3)) {
        Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxSize().background(Brass))
    }
}

@Composable
fun SubtitleMenu(
    tracks: List<PlaybackTrack>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .padding(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Night2),
    ) {
        LazyColumn(contentPadding = PaddingValues(8.dp)) {
            item {
                SubtitleMenuRow(label = "Off", selected = selectedIndex == null, onClick = { onSelect(null) })
            }
            items(tracks.size) { index ->
                SubtitleMenuRow(
                    label = tracks[index].label,
                    selected = selectedIndex == index,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun SubtitleMenuRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) Night3 else Color.Transparent)
            .border(2.dp, if (focused) BrassHot else Color.Transparent, RoundedCornerShape(4.dp)),
    ) {
        Text(text = label, color = if (selected) Bone else Ash, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
    }
}

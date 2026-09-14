package com.ott.tv.ui.player.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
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

/** Matches the web player's own rate set (`PlayerControls.tsx`), so speed selection behaves
 *  the same on both platforms. */
private val PLAYBACK_SPEEDS = listOf(
    "1x" to 1f,
    "1.25x" to 1.25f,
    "1.5x" to 1.5f,
    "1.75x" to 1.75f,
    "2x" to 2f,
)

/** The whole visible control layer over the video surface — title, transport controls,
 *  progress, subtitle/speed menus, and the next-episode prompt. Purely driven by the state and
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
    playbackSpeed: Float,
    playPauseFocusRequester: FocusRequester,
    onPlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onPlayNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var subtitleMenuOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }

    // The control row drives its own left/right focus order directly, instead of relying on
    // Compose's default geometric focus search — confirmed live that search got permanently
    // stuck on the skip-forward button and never reached Speed (tv-material3's IconButton scales
    // up on focus, and with these buttons packed tightly that scale animation likely throws off
    // the geometric candidate search).
    //
    // A per-button onPreviewKeyEvent was tried first and was still flaky: IconButton has its own
    // internal handling for directional keys, and depending on timing it sometimes won the race
    // against an external requestFocus() call. A single handler on the Row itself is immune to
    // that — the Row is a strict ancestor of every button, so tunneling always reaches it before
    // any individual button's internal handling gets a chance, regardless of timing.
    val hasSubtitles = subtitleTracks.isNotEmpty()
    val skipBackFocusRequester = remember { FocusRequester() }
    val skipForwardFocusRequester = remember { FocusRequester() }
    val subtitlesFocusRequester = remember { FocusRequester() }
    val speedFocusRequester = remember { FocusRequester() }
    val buttonRequesters = remember(hasSubtitles) {
        buildList {
            add(skipBackFocusRequester)
            add(playPauseFocusRequester)
            add(skipForwardFocusRequester)
            if (hasSubtitles) add(subtitlesFocusRequester)
            add(speedFocusRequester)
        }
    }
    // Kept in sync by each button's onFocusChanged below, so it reflects focus however it
    // actually arrived (initial auto-focus, a remote press, anything) rather than only what this
    // Row itself has driven.
    var focusedButtonIndex by remember { mutableStateOf(1) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(48.dp)) {
            Text(text = session.title, color = Bone, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            session.subtitle?.let { Text(text = it, color = Ash, fontSize = 14.sp) }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ProgressBar(positionMs = positionMs, durationMs = durationMs, modifier = Modifier.fillMaxWidth())

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val delta = when (event.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> return@onPreviewKeyEvent false
                    }
                    val targetIndex = focusedButtonIndex + delta
                    buttonRequesters.getOrNull(targetIndex)?.let {
                        // Updated synchronously rather than waiting for the onFocusChanged
                        // callbacks below to catch up — confirmed live that requestFocus()'s
                        // actual effect lags a frame behind, so a second key press arriving
                        // before that callback fires would otherwise recompute from the stale
                        // index and repeatedly target the same neighbor instead of advancing.
                        focusedButtonIndex = targetIndex
                        it.requestFocus()
                        true
                    } ?: false
                },
            ) {
                IconButton(
                    onClick = onSkipBack,
                    modifier = Modifier
                        .focusRequester(skipBackFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 0 },
                ) {
                    Icon(imageVector = Icons.Filled.Replay10, contentDescription = "Skip back 10 seconds")
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier
                        .focusRequester(playPauseFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 1 },
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                    )
                }
                IconButton(
                    onClick = onSkipForward,
                    modifier = Modifier
                        .focusRequester(skipForwardFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 2 },
                ) {
                    Icon(imageVector = Icons.Filled.Forward10, contentDescription = "Skip forward 10 seconds")
                }
                if (hasSubtitles) {
                    IconButton(
                        onClick = { subtitleMenuOpen = true },
                        modifier = Modifier
                            .focusRequester(subtitlesFocusRequester)
                            .onFocusChanged { if (it.isFocused) focusedButtonIndex = 3 },
                    ) {
                        Icon(imageVector = Icons.Filled.Subtitles, contentDescription = "Subtitles")
                    }
                }
                IconButton(
                    onClick = { speedMenuOpen = true },
                    modifier = Modifier
                        .focusRequester(speedFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = buttonRequesters.lastIndex },
                ) {
                    Icon(imageVector = Icons.Filled.Speed, contentDescription = "Playback speed")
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

        if (speedMenuOpen) {
            SpeedMenu(
                selectedSpeed = playbackSpeed,
                onSelect = { speed ->
                    onSelectSpeed(speed)
                    speedMenuOpen = false
                },
                onDismiss = { speedMenuOpen = false },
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

/** Closes a menu on Back instead of letting it fall through to the screen's root handler,
 *  which treats Back as "exit the player" — confirmed live that without this, Back while a
 *  menu was open skipped straight past the menu and exited to the previous screen. */
private fun Modifier.dismissOnBack(onDismiss: () -> Unit): Modifier = onPreviewKeyEvent { event ->
    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
        onDismiss()
        true
    } else {
        false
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
    // "Off" is virtual index 0, tracks are 1..n.
    val selectedRowIndex = (selectedIndex?.plus(1)) ?: 0
    NavigableMenu(rowCount = tracks.size + 1, selectedRowIndex = selectedRowIndex, onDismiss = onDismiss) { requesterFor ->
        item {
            MenuRow(
                label = "Off",
                selected = selectedIndex == null,
                onClick = { onSelect(null) },
                modifier = requesterFor(0),
            )
        }
        items(tracks.size) { index ->
            MenuRow(
                label = tracks[index].label,
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                modifier = requesterFor(index + 1),
            )
        }
    }
}

@Composable
fun SpeedMenu(
    selectedSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectedRowIndex = PLAYBACK_SPEEDS.indexOfFirst { it.second == selectedSpeed }.coerceAtLeast(0)
    NavigableMenu(rowCount = PLAYBACK_SPEEDS.size, selectedRowIndex = selectedRowIndex, onDismiss = onDismiss) { requesterFor ->
        items(PLAYBACK_SPEEDS.size) { index ->
            val (label, speed) = PLAYBACK_SPEEDS[index]
            MenuRow(
                label = label,
                selected = selectedSpeed == speed,
                onClick = { onSelect(speed) },
                modifier = requesterFor(index),
            )
        }
    }
}

/** Shared shell for the subtitle/speed menus: an outer Surface that dismisses on Back or an
 *  outside click, driving its own Up/Down focus order for the same reason the control row drives
 *  its own Left/Right (see that row's comment) — confirmed live this LazyColumn's default
 *  vertical search has the identical "advances once, then gets stuck" failure. `requesterFor`
 *  hands each row the modifier it needs to participate in that order; row content and the initial
 *  selection are the caller's own concern. */
@Composable
private fun NavigableMenu(
    rowCount: Int,
    selectedRowIndex: Int,
    onDismiss: () -> Unit,
    content: LazyListScope.(requesterFor: (Int) -> Modifier) -> Unit,
) {
    val rowRequesters = remember(rowCount) { List(rowCount) { FocusRequester() } }
    var focusedRowIndex by remember { mutableStateOf(selectedRowIndex) }
    LaunchedEffect(Unit) { runCatching { rowRequesters[selectedRowIndex].requestFocus() } }

    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .padding(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Night2)
            .dismissOnBack(onDismiss)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val delta = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onPreviewKeyEvent false
                }
                val targetIndex = focusedRowIndex + delta
                rowRequesters.getOrNull(targetIndex)?.let {
                    focusedRowIndex = targetIndex
                    it.requestFocus()
                    true
                } ?: false
            },
    ) {
        LazyColumn(contentPadding = PaddingValues(8.dp)) {
            content { index -> Modifier.focusRequester(rowRequesters[index]) }
        }
    }
}

@Composable
private fun MenuRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) Night3 else Color.Transparent)
            .border(2.dp, if (focused) BrassHot else Color.Transparent, RoundedCornerShape(4.dp)),
    ) {
        Text(text = label, color = if (selected) Bone else Ash, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
    }
}

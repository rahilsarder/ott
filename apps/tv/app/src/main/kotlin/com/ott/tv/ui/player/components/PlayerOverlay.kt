package com.ott.tv.ui.player.components

import androidx.tv.material3.IconButtonDefaults
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.components.Pill
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.Text
import com.ott.tv.ui.player.PLAYBACK_SPEEDS
import com.ott.tv.ui.player.speedLabel
import com.ott.tv.data.model.PlaybackSession
import com.ott.tv.data.model.PlaybackTrack
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone

/** m:ss under an hour, h:mm:ss at or over it — the convention every TV player uses. */
internal fun formatTimestamp(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** Which popup the overlay is showing, if any.
 *
 *  Deliberately hoisted to PlayerScreen rather than kept private here: onPreviewKeyEvent tunnels
 *  root-to-leaf, so PlayerScreen's root Box sees every D-pad press before the menu does. Without
 *  knowing a menu is up, that root handler swallowed Up for its own "hide the controls" shortcut
 *  — which both stole the key the menu needed and faded the menu out along with the controls. */
enum class PlayerMenu { Subtitles, Speed }

/** The whole visible control layer over the video surface — title, transport controls,
 *  progress, subtitle/speed menus, and the next-episode prompt. Purely driven by the state and
 *  callbacks it's given; PlayerScreen owns all the ExoPlayer calls behind those callbacks. */
@Composable
fun PlayerOverlay(
    session: PlaybackSession,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    subtitleTracks: List<PlaybackTrack>,
    selectedSubtitleIndex: Int?,
    playbackSpeed: Float,
    openMenu: PlayerMenu?,
    subtitleDelayMs: Long,
    onNudgeSubtitle: (Long) -> Unit,
    playPauseFocusRequester: FocusRequester,
    onMenuChange: (PlayerMenu?) -> Unit,
    onPlayPause: () -> Unit,
    onOpenChannels: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    scrubTargetMs: Long?,
    seekable: Boolean,
    timelineFocusRequester: FocusRequester,
    onTimelineFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val channelsFocusRequester = remember { FocusRequester() }
    val live = session.isLive
    val buttonRequesters = remember(hasSubtitles, live) {
        if (live) listOf(playPauseFocusRequester, channelsFocusRequester) else buildList {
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
    var focusedButtonIndex by remember { mutableStateOf(if (live) 0 else 1) }

    var timelineHasFocus by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // Short shades behind the title and the controls only; the middle of the picture stays clear.
        Box(
            modifier = Modifier.fillMaxWidth().height(96.dp).align(Alignment.TopStart)
                .background(Brush.verticalGradient(listOf(Night.copy(alpha = 0.75f), Color.Transparent))),
        )
        Box(
            modifier = Modifier.fillMaxWidth().height(110.dp).align(Alignment.BottomStart)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Night.copy(alpha = 0.85f)))),
        )

        Column(modifier = Modifier.padding(horizontal = 32.dp, vertical = 24.dp)) {
            Text(text = session.title, color = Bone, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            session.subtitle?.let { Text(text = it, color = Ash, fontSize = 12.sp) }
        }

        // Everything on one line: transport, the timeline between its two times, then the settings.
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 32.dp, end = 32.dp, bottom = 18.dp)
                .onPreviewKeyEvent { event ->
                    // Left/Right on the timeline scrub; PlayerScreen handles that.
                    if (event.type != KeyEventType.KeyDown || timelineHasFocus) return@onPreviewKeyEvent false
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
            val playPause: @Composable () -> Unit = {
                TransportButton(
                    icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    description = if (isPlaying) "Pause" else "Play",
                    onClick = onPlayPause,
                    modifier = Modifier
                        .focusRequester(playPauseFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = if (live) 0 else 1 },
                )
            }

            if (live) {
                playPause()
                Text(text = "● Live", color = BrassHot, fontSize = 13.sp)
                Spacer(modifier = Modifier.weight(1f))
                Text(text = "▼ for channels", color = Ash, fontSize = 12.sp)
                Pill(
                    text = "Channels",
                    onClick = onOpenChannels,
                    padding = SmallPill,
                    modifier = Modifier
                        .focusRequester(channelsFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 1 },
                )
            } else {
                TransportButton(
                    icon = Icons.Filled.Replay10,
                    description = "Skip back 10 seconds",
                    onClick = onSkipBack,
                    modifier = Modifier
                        .focusRequester(skipBackFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 0 },
                )
                playPause()
                TransportButton(
                    icon = Icons.Filled.Forward10,
                    description = "Skip forward 10 seconds",
                    onClick = onSkipForward,
                    modifier = Modifier
                        .focusRequester(skipForwardFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = 2 },
                )
                Text(text = formatTimestamp(positionMs), color = Bone, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                Timeline(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    scrubTargetMs = scrubTargetMs,
                    seekable = seekable,
                    focusRequester = timelineFocusRequester,
                    onFocusChanged = {
                        timelineHasFocus = it
                        onTimelineFocusChanged(it)
                    },
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                Text(text = formatTimestamp(durationMs), color = Bone, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
                if (hasSubtitles) {
                    Pill(
                        text = "CC  " + (selectedSubtitleIndex?.let { subtitleTracks.getOrNull(it)?.label } ?: "Off"),
                        onClick = { onMenuChange(PlayerMenu.Subtitles) },
                        padding = SmallPill,
                        modifier = Modifier
                            .semantics { contentDescription = "Subtitles" }
                            .focusRequester(subtitlesFocusRequester)
                            .onFocusChanged { if (it.isFocused) focusedButtonIndex = 3 },
                    )
                }
                Pill(
                    text = speedLabel(playbackSpeed),
                    onClick = { onMenuChange(PlayerMenu.Speed) },
                    padding = SmallPill,
                    modifier = Modifier
                        .semantics { contentDescription = "Playback speed, ${speedLabel(playbackSpeed)}" }
                        .focusRequester(speedFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButtonIndex = buttonRequesters.lastIndex },
                )
            }
        }

        if (openMenu != null) {
            SettingsPanel(
                openedFrom = openMenu,
                tracks = subtitleTracks,
                selectedSubtitle = selectedSubtitleIndex,
                subtitleDelayMs = subtitleDelayMs,
                speed = playbackSpeed,
                onSelectSubtitle = onSelectSubtitle,
                onNudgeSubtitle = onNudgeSubtitle,
                onSelectSpeed = onSelectSpeed,
                onDismiss = { onMenuChange(null) },
            )
        }
    }
}

private val SmallPill = PaddingValues(horizontal = 12.dp, vertical = 6.dp)

/** A round transport control with no backing until it has focus. */
@Composable
private fun TransportButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Bone,
            focusedContainerColor = Bone,
            focusedContentColor = Night,
        ),
        modifier = modifier.size(36.dp),
    ) {
        Icon(imageVector = icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

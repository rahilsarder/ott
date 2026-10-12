package com.ott.tv.ui.player.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night2

/** Long enough to read as a deliberate sweep rather than a flicker, short enough that it is
 *  finished before anyone reaches for the remote. */
private const val FILL_DURATION_MS = 2_000

/**
 * The "Up next" button shown over the last stretch of an episode.
 *
 * Rendered by PlayerScreen rather than by PlayerOverlay, and deliberately so: the overlay is the
 * layer that fades out after 4s of inactivity, and this prompt has to stay on screen while the
 * viewer is watching fullscreen with the controls hidden — that is the whole point of it. It also
 * takes focus on arrival, so OK plays the next episode without the viewer hunting for it.
 *
 * The fill is an entrance animation, not a countdown: it never advances on its own. The player
 * does not advance on its own either — the content here does not carry reliable end timing, so
 * moving to the next episode is always the viewer's own choice, made by pressing OK on this.
 */
@Composable
fun NextEpisodePrompt(
    onPlay: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    // Verified against onFocusChanged and retried per frame, not trusted to a single call:
    // requestFocus() reports success without focus actually landing (see NavigableMenu, which
    // hit exactly this and is the reference for the pattern).
    LaunchedEffect(Unit) {
        repeat(60) {
            if (focused) return@LaunchedEffect
            runCatching { focusRequester.requestFocus() }
            withFrameNanos { }
        }
    }

    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fill.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = FILL_DURATION_MS, easing = LinearEasing),
        )
    }

    Surface(
        onClick = onPlay,
        // Container stays Night2 in every state so the sweep below is the only thing that
        // changes; focus is carried by the border instead. Explicit colors because a
        // tv-material3 Surface overpaints whatever a Modifier.background() drew.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Night2,
            contentColor = Bone,
            focusedContainerColor = Night2,
            focusedContentColor = Bone,
            pressedContainerColor = Night2,
            pressedContentColor = Bone,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, BrassHot),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        modifier = modifier
            .focusRequester(focusRequester)
            // hasFocus, not isFocused: this modifier sits outside the Surface's own focusable,
            // which reports isFocused=false / hasFocus=true when the Surface holds focus.
            .onFocusChanged {
                focused = it.hasFocus
                onFocusChanged(it.hasFocus)
            }
            .clip(RoundedCornerShape(8.dp)),
    ) {
        Column(
            modifier = Modifier
                // Drawn after the Surface's own container and before the text, so the sweep
                // passes between them and leaves both labels legible the whole way across.
                .drawBehind {
                    drawRect(
                        color = Brass.copy(alpha = 0.35f),
                        size = Size(width = size.width * fill.value, height = size.height),
                    )
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = "Up next", color = Ash, fontSize = 12.sp)
            Text(
                text = "Play next episode",
                color = Bone,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

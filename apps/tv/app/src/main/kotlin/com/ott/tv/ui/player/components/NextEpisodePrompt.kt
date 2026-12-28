package com.ott.tv.ui.player.components

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import com.ott.tv.ui.theme.Night3
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.components.Glass
import com.ott.tv.ui.components.PillShape
import com.ott.tv.ui.components.PanelShape
import com.ott.tv.ui.components.CardShape
import coil.compose.AsyncImage
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.background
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
    stillUrl: String?,
    episodeName: String?,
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
        // Container stays the same in every state so the sweep below is the only thing that
        // changes; focus is carried by the border instead. Explicit colors because a
        // tv-material3 Surface overpaints whatever a Modifier.background() drew.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Glass,
            contentColor = Bone,
            focusedContainerColor = Glass,
            focusedContentColor = Bone,
            pressedContainerColor = Glass,
            pressedContentColor = Bone,
        ),
        shape = ClickableSurfaceDefaults.shape(shape = PanelShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.5.dp, BrassHot), shape = PanelShape),
        ),
        modifier = modifier
            .width(330.dp)
            .focusRequester(focusRequester)
            // hasFocus, not isFocused: this modifier sits outside the Surface's own focusable,
            // which reports isFocused=false / hasFocus=true when the Surface holds focus.
            .onFocusChanged {
                focused = it.hasFocus
                onFocusChanged(it.hasFocus)
            },
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AsyncImage(
                model = stillUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(128.dp).aspectRatio(16f / 9f).clip(CardShape).background(Night3),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = "Up next", color = Brass, fontSize = 11.sp)
                episodeName?.let { Text(text = it, color = Bone, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Text(
                    text = "▶  Play next episode",
                    color = Night,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PillShape)
                        .background(Bone)
                        // The sweep fills the button once, as an entrance.
                        .drawBehind {
                            drawRect(color = BrassHot, size = Size(width = size.width * fill.value, height = size.height))
                        }
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}

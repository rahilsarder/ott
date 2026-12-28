package com.ott.tv.ui.player.components

import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val ThumbSize = 16.dp
private val BubbleWidth = 88.dp

/**
 * The player's progress bar, and the thing the viewer scrubs. When [seekable] it takes focus (the
 * bar thickens and a thumb appears); a pending scrub shows as a lighter fill between where the
 * video is and where it will jump to, with a time bubble above the thumb. A live stream or an
 * unknown duration gets the plain, unfocusable bar.
 *
 * The key handling lives in PlayerScreen — this only draws.
 */
@Composable
fun Timeline(
    positionMs: Long,
    durationMs: Long,
    scrubTargetMs: Long?,
    seekable: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val trackHeight by animateDpAsState(if (focused) 8.dp else 4.dp, label = "timelineHeight")

    fun fractionOf(ms: Long): Float =
        if (durationMs > 0) (ms.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    val playedFraction = fractionOf(positionMs)
    val shownMs = scrubTargetMs ?: positionMs
    val shownFraction = fractionOf(shownMs)

    val focusModifier = if (seekable) {
        Modifier
            .focusRequester(focusRequester)
            .onFocusChanged {
                focused = it.isFocused
                onFocusChanged(it.isFocused)
            }
            .focusable()
    } else {
        Modifier
    }

    BoxWithConstraints(modifier = modifier.then(focusModifier).fillMaxWidth().height(ThumbSize + 8.dp)) {
        val barWidth = maxWidth

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(trackHeight / 2))
                .background(Color(0x38EDE6DA)),
        ) {
            if (scrubTargetMs != null) {
                val from = minOf(playedFraction, shownFraction)
                val to = maxOf(playedFraction, shownFraction)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = barWidth * from)
                        .width(barWidth * (to - from))
                        .height(trackHeight)
                        .background(Bone.copy(alpha = 0.35f)),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(barWidth * playedFraction)
                    .height(trackHeight)
                    .background(Brass),
            )
        }

        if (focused) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = thumbOffset(barWidth, shownFraction))
                    .size(ThumbSize)
                    .clip(CircleShape)
                    .background(Bone),
            )
        }

        if (scrubTargetMs != null) {
            val bubbleX = (barWidth * shownFraction - BubbleWidth / 2)
                .coerceIn(0.dp, (barWidth - BubbleWidth).coerceAtLeast(0.dp))
            Text(
                text = formatTimestamp(scrubTargetMs),
                color = Bone,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = bubbleX, y = (-40).dp)
                    .width(BubbleWidth)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Night3)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

/** Centres the thumb on [fraction] of the bar without letting it hang off either end. */
private fun thumbOffset(barWidth: Dp, fraction: Float): Dp =
    (barWidth * fraction - ThumbSize / 2).coerceIn(0.dp, (barWidth - ThumbSize).coerceAtLeast(0.dp))

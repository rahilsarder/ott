package com.ott.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2
import com.ott.tv.ui.theme.Night3

/** Android 9 boxes cannot blur, so "glass" is a nearly opaque fill with a lit edge. */
val Glass = Color(0xF01A1713)
val GlassEdge = Color(0x24FFFFFF)
val CardShape = RoundedCornerShape(10.dp)
val PanelShape = RoundedCornerShape(18.dp)
val PillShape = RoundedCornerShape(50)

fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = PanelShape): Modifier =
    clip(shape).background(Glass).border(1.dp, GlassEdge, shape)

/**
 * Asks until focus has really landed. A single requestFocus() can report success and do
 * nothing while the screen is still settling (see NavigableMenu).
 */
@Composable
fun Modifier.autoFocus(enabled: Boolean = true): Modifier {
    if (!enabled) return this
    val requester = remember { FocusRequester() }
    var landed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        repeat(60) {
            if (landed) return@LaunchedEffect
            runCatching { requester.requestFocus() }
            withFrameNanos { }
        }
    }
    return focusRequester(requester).onFocusChanged { if (it.hasFocus) landed = true }
}

/** A card with the one focus treatment used everywhere: a brass ring, no colour wash. */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CardShape,
    scale: Float = 1f,
    enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Night3,
            focusedContainerColor = Night3,
            pressedContainerColor = Night3,
            disabledContainerColor = Night2,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = scale),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.5.dp, BrassHot), shape = shape),
        ),
        content = content,
    )
}

/**
 * The pill used for buttons and filter chips. [selected] is the chosen value (bone); focus
 * is brass, so "where the remote is" and "what is picked" never look the same.
 */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape = PillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Bone else Color(0x24EDE6DA),
            contentColor = if (selected) Night else Bone,
            focusedContainerColor = BrassHot,
            focusedContentColor = Night,
            pressedContainerColor = BrassHot,
            pressedContentColor = Night,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(text = text, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(padding))
    }
}

/** A fact, not a control. */
@Composable
fun FactPill(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Bone,
        fontSize = 12.sp,
        modifier = modifier.clip(PillShape).background(Color(0x24EDE6DA)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * Empty, error and loading-failed states. The action, when there is one, takes focus:
 * without something focused the nav rail keeps the remote and stays open.
 */
@Composable
fun StateMessage(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.widthIn(max = 420.dp).clip(PanelShape).background(Night2).padding(horizontal = 40.dp, vertical = 32.dp),
        ) {
            Text(text = title, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            detail?.let { Text(text = it, color = Ash, fontSize = 13.sp, textAlign = TextAlign.Center) }
            action?.let { Pill(text = it, onClick = onAction, modifier = Modifier.autoFocus()) }
        }
    }
}

/** A block standing in for artwork that has not arrived. */
@Composable
fun Skeleton(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = CardShape) {
    Box(modifier = modifier.clip(shape).background(Night3))
}

/** Skeleton for the grid screens: a wide row, then posters. */
@Composable
fun GridSkeleton(start: Dp, modifier: Modifier = Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.padding(start = start, end = 48.dp, top = 16.dp),
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(7) { Skeleton(Modifier.weight(1f).aspectRatio(2f / 3f)) }
            }
        }
    }
}


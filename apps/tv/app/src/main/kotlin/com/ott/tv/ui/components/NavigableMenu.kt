package com.ott.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2
import com.ott.tv.ui.theme.Night3

/** Closes a menu (or any dismissible popup) on Back instead of letting it fall through to a
 *  screen's root handler, which typically treats Back as "leave this screen" — confirmed live,
 *  on the Player's Subtitle/Speed menus, that without this Back skipped straight past an open
 *  menu and exited the whole screen instead of just closing it. */
fun Modifier.dismissOnBack(onDismiss: () -> Unit): Modifier = onPreviewKeyEvent { event ->
    if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
        onDismiss()
        true
    } else {
        false
    }
}

/**
 * Shared shell for any popup selection list (subtitle track, playback speed, a browse filter).
 * Dismisses on Back or an outside click and drives its own Up/Down order.
 *
 * The rows are a plain Column, deliberately not a LazyColumn: this menu drives focus with
 * FocusRequesters, and those only work on composed nodes. With a lazy list the initial
 * requestFocus() routinely lost a race against composition, failed silently, and left focus on
 * whatever opened the menu — so D-pad presses moved the screen behind the menu instead of the
 * menu itself. These lists are at most a few dozen rows; composing them all is cheap.
 */
@Composable
fun NavigableMenu(
    rowCount: Int,
    selectedRowIndex: Int,
    onDismiss: () -> Unit,
    content: @Composable (requesterFor: (Int) -> Modifier) -> Unit,
) {
    if (rowCount <= 0) return
    val rowRequesters = remember(rowCount) { List(rowCount) { FocusRequester() } }
    var focusedRowIndex by remember(rowCount) {
        mutableStateOf(selectedRowIndex.coerceIn(0, rowCount - 1))
    }

    // requestFocus() not throwing is not proof it stuck — confirmed live that it can report
    // success while real focus stays exactly where it was (the underlying screen), leaving the
    // menu showing but visually unfocused and every D-pad press moving the screen behind it
    // instead. Tracked here from the dialog's own onFocusChanged, which reflects what actually
    // happened, and retried every frame (well past the old fixed-10 budget) until it does.
    var dialogHasFocus by remember(rowCount) { mutableStateOf(false) }
    LaunchedEffect(rowCount) {
        repeat(60) {
            if (dialogHasFocus) return@LaunchedEffect
            runCatching { rowRequesters[focusedRowIndex].requestFocus() }
            withFrameNanos { }
        }
    }

    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .padding(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Night2)
            .onFocusChanged { dialogHasFocus = it.hasFocus }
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
                } ?: true // consume at the ends so the screen behind never moves instead
            },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            content { index -> Modifier.focusRequester(rowRequesters[index]) }
        }
    }
}

@Composable
fun MenuRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        // Explicit colors, not Modifier.background(): a tv-material3 Surface paints its own
        // container color per interaction state over anything a modifier drew, and its default
        // focused container is a near-white inverseSurface — which is what turned a focused row
        // into a blank light bar with unreadable text.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Night3 else Color.Transparent,
            contentColor = if (selected) Bone else Ash,
            focusedContainerColor = Brass,
            focusedContentColor = Night,
            pressedContainerColor = Brass,
            pressedContentColor = Night,
        ),
        // No focus scale. tv-material3 defaults focusedScale to 1.1f, which is right for a
        // free-standing card but wrong for a full-width row: scale is a draw-time transform
        // about the centre, so a row this wide grows ~85px past each edge of the menu and drags
        // its left-aligned label out past the dialog's clip bounds. Confirmed live — a focused
        // "Thriller (4119)" rendered as "ller (4119)", and a focused "All" vanished entirely.
        // The Brass container already signals focus perfectly well without it.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)),
    ) {
        // No explicit color: it inherits contentColor from the Surface, so it stays legible in
        // every state.
        Text(text = label, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
    }
}

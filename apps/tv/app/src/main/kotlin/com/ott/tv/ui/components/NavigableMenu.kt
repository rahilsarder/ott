package com.ott.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.BrassHot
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

/** Shared shell for any popup selection list (subtitle track, playback speed, a browse filter,
 *  ...): an outer Surface that dismisses on Back or an outside click, driving its own explicit
 *  Up/Down focus order — confirmed live that a plain LazyColumn's default vertical focus search
 *  advances once then gets permanently stuck, the same class of failure as the Player's control
 *  row (see that row's own comment in PlayerOverlay.kt for the full story). `requesterFor` hands
 *  each row the modifier it needs to participate in that order; row content and which row starts
 *  selected are the caller's own concern. */
@Composable
fun NavigableMenu(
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
fun MenuRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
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

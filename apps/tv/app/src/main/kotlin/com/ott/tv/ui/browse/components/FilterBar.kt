package com.ott.tv.ui.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.Text

/** Genre/Language/Sort buttons above the grid. Drives its own explicit Left/Right focus order,
 *  since all three buttons are always composed together in a plain Row (unlike the grid below,
 *  where the equivalent trick broke because a lazy container doesn't keep every item composed).
 *  Down is not handled here — it falls through to Compose's default search, which correctly
 *  lands on whichever grid row is actually on screen. The three FocusRequesters are owned by the
 *  caller (not created internally) so it can also restore focus to whichever button opened a
 *  filter menu after a selection is made. */
@Composable
fun FilterBar(
    genreLabel: String,
    languageLabel: String,
    sortLabel: String,
    onGenreClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onSortClick: () -> Unit,
    genreFocusRequester: FocusRequester,
    languageFocusRequester: FocusRequester,
    sortFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val requesters = remember { listOf(genreFocusRequester, languageFocusRequester, sortFocusRequester) }
    var focusedIndex by remember { mutableStateOf(0) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val delta = when (event.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            val targetIndex = focusedIndex + delta
            requesters.getOrNull(targetIndex)?.let {
                focusedIndex = targetIndex
                it.requestFocus()
                true
            } ?: false
        },
    ) {
        Button(
            onClick = onGenreClick,
            modifier = Modifier.focusRequester(genreFocusRequester).onFocusChanged { if (it.isFocused) focusedIndex = 0 },
        ) {
            Text(text = genreLabel)
        }
        Button(
            onClick = onLanguageClick,
            modifier = Modifier.focusRequester(languageFocusRequester).onFocusChanged { if (it.isFocused) focusedIndex = 1 },
        ) {
            Text(text = languageLabel)
        }
        Button(
            onClick = onSortClick,
            modifier = Modifier.focusRequester(sortFocusRequester).onFocusChanged { if (it.isFocused) focusedIndex = 2 },
        ) {
            Text(text = sortLabel)
        }
    }
}

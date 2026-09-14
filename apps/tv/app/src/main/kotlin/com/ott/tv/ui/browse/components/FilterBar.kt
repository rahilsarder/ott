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

/** Genre/Language/Sort buttons above the grid. Drives its own explicit Left/Right focus order
 *  (see BrowseGrid's own comment for why default search isn't trusted in this app) and forwards
 *  Down to whatever the caller says should receive it — normally the grid's first item. */
@Composable
fun FilterBar(
    genreLabel: String,
    languageLabel: String,
    sortLabel: String,
    onGenreClick: () -> Unit,
    onLanguageClick: () -> Unit,
    onSortClick: () -> Unit,
    genreFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val languageFocusRequester = remember { FocusRequester() }
    val sortFocusRequester = remember { FocusRequester() }
    val requesters = remember { listOf(genreFocusRequester, languageFocusRequester, sortFocusRequester) }
    var focusedIndex by remember { mutableStateOf(0) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (event.key) {
                Key.DirectionLeft, Key.DirectionRight -> {
                    val delta = if (event.key == Key.DirectionLeft) -1 else 1
                    val targetIndex = focusedIndex + delta
                    requesters.getOrNull(targetIndex)?.let {
                        focusedIndex = targetIndex
                        it.requestFocus()
                        true
                    } ?: false
                }
                Key.DirectionDown -> {
                    runCatching { downFocusRequester.requestFocus() }
                    true
                }
                else -> false
            }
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

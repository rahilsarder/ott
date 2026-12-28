package com.ott.tv.ui.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/** Six per row, so 26 letters and 10 digits tile exactly into six rows with no ragged edge. */
private val KEY_ROWS = listOf(
    "ABCDEF",
    "GHIJKL",
    "MNOPQR",
    "STUVWX",
    "YZ0123",
    "456789",
)

private val KeySize = 44.dp
private val KeyGap = 6.dp

/**
 * The on-screen keyboard. Drawn in-app rather than deferring to Android's leanback IME, which
 * is what every TV streaming app does — and here it also avoids handing focus to an external
 * window and taking it back, the boundary behind every focus defect this app has had.
 *
 * A plain Column of Rows, never a lazy container: every key stays composed, and Compose's own
 * directional focus search handles a uniform grid like this correctly, so no key needs its
 * focus driven by hand. Only the very first key does, on arrival — see SearchScreen.
 */
@Composable
fun SearchKeyboard(
    onKey: (Char) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    firstKeyFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(KeyGap)) {
        KEY_ROWS.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
                row.forEachIndexed { columnIndex, char ->
                    KeyCap(
                        label = char.toString(),
                        onClick = { onKey(char) },
                        modifier = Modifier
                            .size(KeySize)
                            .then(
                                if (rowIndex == 0 && columnIndex == 0) {
                                    Modifier.focusRequester(firstKeyFocusRequester)
                                } else {
                                    Modifier
                                }
                            ),
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(KeyGap)) {
            KeyCap(
                label = "SPACE",
                onClick = onSpace,
                modifier = Modifier.height(KeySize).width(KeySize * 4 + KeyGap * 3),
            )
            KeyCap(
                label = "DEL",
                onClick = onBackspace,
                modifier = Modifier.height(KeySize).width(KeySize * 2 + KeyGap),
            )
        }
    }
}

@Composable
private fun KeyCap(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        // Explicit colors, not Modifier.background(): a tv-material3 Surface paints its own
        // container color per interaction state over anything a modifier drew, and its default
        // focused container is a near-white inverseSurface.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Night3,
            contentColor = Bone,
            focusedContainerColor = BrassHot,
            focusedContentColor = Night,
            pressedContainerColor = BrassHot,
            pressedContentColor = Night,
        ),
        // The default 1.1x focus scale is kept deliberately. It clips text only on full-width
        // rows that grow past their container's clip bounds (see MenuRow, which had to turn it
        // off); a small key with centred text grows into its own gap and reads as a lift.
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // No explicit color: it inherits contentColor, so it stays legible in every state.
            Text(text = label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

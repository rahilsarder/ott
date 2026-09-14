package com.ott.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

/**
 * Proves the resume-resolution and navigation logic (Home hero, Title Detail,
 * episode cards) end to end without building real playback — that is Player's
 * own future milestone (Media3 is already a dependency, still unused).
 *
 * Explicitly focusable and self-focusing on arrival, same reason as StubScreen:
 * with nothing focusable here, a D-pad press has nowhere to go and the nav rail
 * (or, from Title Detail, that screen's own focus) never releases.
 */
@Composable
fun PlayerStubScreen(kind: String, id: String) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(48.dp)
            .focusRequester(focusRequester)
            .focusable(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Would play $kind $id", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = "Player is a future milestone", color = Ash, fontSize = 14.sp)
    }
}

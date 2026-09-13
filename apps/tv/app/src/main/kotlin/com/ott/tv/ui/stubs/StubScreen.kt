package com.ott.tv.ui.stubs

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
 * Placeholder destination — replaced one-for-one as each screen's milestone lands.
 *
 * Explicitly focusable and self-focusing on arrival: with nothing focusable here,
 * a D-pad press has nowhere to send focus after navigating in from the rail, so
 * the rail's own item keeps focus and the drawer never collapses back down.
 */
@Composable
fun StubScreen(title: String) {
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
        Text(text = title, color = Bone, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Text(text = "Coming soon", color = Ash, fontSize = 16.sp)
    }
}

@Composable
fun TitleStubScreen(slug: String) = StubScreen(title = slug)

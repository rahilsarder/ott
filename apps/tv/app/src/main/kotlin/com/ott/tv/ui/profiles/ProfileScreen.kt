package com.ott.tv.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.data.model.Profile
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsState()

    // Single-attempt, not the retry-per-frame pattern: this screen's content
    // (both buttons) is unconditionally present from the first frame, the same
    // shape as BrowseScreen's BrowseError/BrowseEmpty, which use the same call.
    val switchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { switchFocusRequester.requestFocus() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(top = 32.dp, bottom = 16.dp, start = NavRailContentInset),
    ) {
        Text(
            text = "Profile",
            color = Bone,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 32.dp),
        )

        val current = profile
        if (current != null) {
            ProfileSummary(profile = current)
            Spacer(modifier = Modifier.height(32.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = viewModel::switchProfile,
                modifier = Modifier.focusRequester(switchFocusRequester),
            ) { Text(text = "Switch Profile") }
            Button(onClick = viewModel::signOut) { Text(text = "Sign Out") }
        }
    }
}

/** Not focusable: identical avatar rendering to ProfilePickerScreen.ProfileTile,
 *  minus the Surface/onClick — this is a passive summary, not a pickable tile. */
@Composable
private fun ProfileSummary(profile: Profile, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(avatarColor(profile.avatarKey)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = profile.name.take(1).uppercase(),
                color = Night,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = profile.name, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }
}

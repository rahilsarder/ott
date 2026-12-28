package com.ott.tv.ui.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.ott.tv.data.model.PlaybackTrack
import com.ott.tv.ui.components.OptionRow
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.components.autoFocus
import com.ott.tv.ui.components.glass
import com.ott.tv.ui.player.PLAYBACK_SPEEDS
import com.ott.tv.ui.player.SUBTITLE_STEP_MS
import com.ott.tv.ui.player.subtitleDelayLabel
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass

/** Subtitles, their timing and playback speed in one panel. A Dialog, so Back closes only it. */
@Composable
fun SettingsPanel(
    openedFrom: PlayerMenu,
    tracks: List<PlaybackTrack>,
    selectedSubtitle: Int?,
    subtitleDelayMs: Long,
    speed: Float,
    onSelectSubtitle: (Int?) -> Unit,
    onNudgeSubtitle: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize().padding(end = 32.dp, bottom = 66.dp, top = 16.dp), contentAlignment = Alignment.BottomEnd) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.glass().padding(18.dp)) {
                if (tracks.isNotEmpty()) {
                    val focusSubtitles = openedFrom == PlayerMenu.Subtitles
                    Column(modifier = Modifier.width(250.dp)) {
                        Heading("Subtitles")
                        Column(modifier = Modifier.heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
                            OptionRow("Off", selectedSubtitle == null, { onSelectSubtitle(null) }, Modifier.autoFocus(focusSubtitles && selectedSubtitle == null))
                            tracks.forEachIndexed { index, track ->
                                OptionRow(
                                    label = track.label,
                                    selected = selectedSubtitle == index,
                                    onClick = { onSelectSubtitle(index) },
                                    modifier = Modifier.autoFocus(focusSubtitles && selectedSubtitle == index),
                                )
                            }
                        }
                        Heading("Timing")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Pill(text = "− Sooner", onClick = { onNudgeSubtitle(-SUBTITLE_STEP_MS) })
                            Text(text = subtitleDelayLabel(subtitleDelayMs), color = Bone, fontSize = 13.sp)
                            Pill(text = "+ Later", onClick = { onNudgeSubtitle(SUBTITLE_STEP_MS) })
                        }
                    }
                }
                Column(modifier = Modifier.width(130.dp)) {
                    Heading("Speed")
                    val focusSpeed = openedFrom == PlayerMenu.Speed
                    PLAYBACK_SPEEDS.forEach { (label, value) ->
                        OptionRow(label, speed == value, { onSelectSpeed(value) }, Modifier.autoFocus(focusSpeed && speed == value))
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text = text, color = Brass, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
}

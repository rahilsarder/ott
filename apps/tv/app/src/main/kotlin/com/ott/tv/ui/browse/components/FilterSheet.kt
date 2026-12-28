package com.ott.tv.ui.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import com.ott.tv.data.model.FacetBucket
import com.ott.tv.ui.browse.BrowseUiState
import com.ott.tv.ui.browse.SORT_OPTIONS
import com.ott.tv.ui.browse.shortlistLanguages
import com.ott.tv.ui.components.OptionRow
import com.ott.tv.ui.components.Pill
import com.ott.tv.ui.components.autoFocus
import com.ott.tv.ui.components.glass
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass

/**
 * Language, genre and sort in one panel from the right. A Dialog, so the remote cannot
 * wander into the grid behind it and Back closes just the panel. Choices apply at once.
 */
@Composable
fun FilterSheet(
    state: BrowseUiState.Loaded,
    noun: String,
    onGenre: (String?) -> Unit,
    onLanguage: (String?) -> Unit,
    onSort: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxHeight().padding(10.dp).width(440.dp).glass().padding(18.dp),
            ) {
                Text(text = "Filters", color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.weight(1f)) {
                    OptionColumn("Language", shortlistLanguages(state.facets.language), state.language, onLanguage, focusSelected = true, modifier = Modifier.weight(1f))
                    OptionColumn("Genre", state.facets.genre, state.genre, onGenre, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SORT_OPTIONS.forEach { (value, label) ->
                        Pill(text = label, selected = state.sort == value, onClick = { onSort(value) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(
                        text = if (state.isRefreshing) "Updating…" else "Show ${"%,d".format(state.total)} $noun",
                        onClick = onDismiss,
                    )
                    Pill(text = "Clear", onClick = onClear)
                }
            }
        }
    }
}

@Composable
private fun OptionColumn(
    heading: String,
    buckets: List<FacetBucket>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    focusSelected: Boolean = false,
) {
    Column(modifier = modifier) {
        Text(text = heading, color = Brass, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
            OptionRow("All", selected == null, { onSelect(null) }, Modifier.autoFocus(focusSelected && selected == null))
            buckets.forEach { bucket ->
                OptionRow(
                    label = bucket.label,
                    selected = selected == bucket.value,
                    onClick = { onSelect(bucket.value) },
                    modifier = Modifier.autoFocus(focusSelected && selected == bucket.value),
                    trailing = "%,d".format(bucket.count),
                )
            }
        }
    }
}

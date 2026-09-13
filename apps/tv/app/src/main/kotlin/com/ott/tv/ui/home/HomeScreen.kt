package com.ott.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.home.components.RailRow
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun HomeScreen(
    onTitleClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is HomeUiState.Loading ->
                Text(text = "Loading…", color = Bone, modifier = Modifier.align(Alignment.Center))

            is HomeUiState.Error ->
                Text(text = current.message, color = Bone, modifier = Modifier.align(Alignment.Center))

            is HomeUiState.Loaded ->
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(vertical = 32.dp),
                ) {
                    items(current.rails, key = { it.id }) { rail ->
                        RailRow(rail = rail, onTitleClick = onTitleClick)
                    }
                }
        }
    }
}

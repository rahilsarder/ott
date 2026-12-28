package com.ott.tv.ui.titledetail

import com.ott.tv.ui.player.EpisodeCatalog
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import com.ott.tv.ui.components.StateMessage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.data.model.CreditSummary
import com.ott.tv.ui.home.components.PosterCard
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.titledetail.components.EpisodeCard
import com.ott.tv.ui.titledetail.components.PersonCard
import com.ott.tv.ui.titledetail.components.SeasonSelector
import com.ott.tv.ui.titledetail.components.TitleDetailHero
import com.ott.tv.ui.titledetail.components.TitleDetailSkeleton
import com.ott.tv.ui.titledetail.components.isPlayable

@Composable
fun TitleDetailScreen(
    onWatch: (kind: String, id: String) -> Unit,
    onTitleClick: (String) -> Unit,
    viewModel: TitleDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    // Brings the Play/Resume label and episode progress up to date on the way back from the
    // player. The resume during first composition is a no-op (refresh() waits for the first load).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val playFocusRequester = remember { FocusRequester() }
    val watchlistFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val loadedDetail = (state as? TitleDetailUiState.Loaded)?.detail
    LaunchedEffect(loadedDetail != null) {
        if (loadedDetail != null) {
            runCatching {
                if (loadedDetail.isPlayable) playFocusRequester.requestFocus() else watchlistFocusRequester.requestFocus()
            }
        }
    }

    // Same scroll-pin fix as HomeScreen — see Global Constraints. Detail's hero
    // gives initial focus to a button inside the first LazyColumn item exactly
    // like Home's does, so the same delayed-auto-scroll risk applies here too.
    var isPlayFocused by remember { mutableStateOf(false) }
    var isWatchlistFocused by remember { mutableStateOf(false) }
    val isHeroActionFocused = isPlayFocused || isWatchlistFocused
    LaunchedEffect(isHeroActionFocused) {
        if (isHeroActionFocused) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> if (index != 0 || offset != 0) listState.scrollToItem(0) }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is TitleDetailUiState.Loading -> TitleDetailSkeleton()

            is TitleDetailUiState.Error -> StateMessage(
                title = "Couldn't load this title",
                detail = current.message,
                action = "Try again",
                onAction = viewModel::load,
            )

            is TitleDetailUiState.Loaded -> {
                var selectedSeasonId by remember(current.detail.id) {
                    mutableStateOf(current.detail.seasons.firstOrNull()?.id.orEmpty())
                }
                val selectedSeason = current.detail.seasons.firstOrNull { it.id == selectedSeasonId }
                LaunchedEffect(current.detail.id) {
                    EpisodeCatalog.remember(current.detail.seasons.flatMap { it.episodes })
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item(key = "hero") {
                        TitleDetailHero(
                            detail = current.detail,
                            onPlay = {
                                val detail = current.detail
                                val resume = detail.resume
                                when {
                                    resume != null -> onWatch(resume.kind, resume.id)
                                    // Never-started movie: resume is null even though it's
                                    // playable (see TitleDetail.isPlayable), so fall back to
                                    // starting it from the beginning, same as the web app.
                                    detail.type == "MOVIE" && detail.streamPath != null -> onWatch("movie", detail.id)
                                }
                            },
                            onToggleWatchlist = viewModel::toggleWatchlist,
                            playFocusRequester = playFocusRequester,
                            watchlistFocusRequester = watchlistFocusRequester,
                            onPlayFocusChanged = { isPlayFocused = it },
                            onWatchlistFocusChanged = { isWatchlistFocused = it },
                        )
                    }

                    if (current.detail.seasons.isNotEmpty()) {
                        item(key = "season-selector") {
                            SeasonSelector(
                                seasons = current.detail.seasons,
                                selectedSeasonId = selectedSeasonId,
                                onSeasonSelected = { selectedSeasonId = it },
                            )
                        }
                        item(key = "episodes") {
                            // The story of whichever episode the remote is on.
                            var focusedEpisodeId by remember(selectedSeasonId) { mutableStateOf<String?>(null) }
                            val episodes = selectedSeason?.episodes.orEmpty().distinctBy { it.id }
                            val story = (episodes.firstOrNull { it.id == focusedEpisodeId } ?: episodes.firstOrNull())?.synopsis
                            Column {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
                            ) {
                                items(episodes, key = { it.id }) { episode ->
                                    EpisodeCard(
                                        episode = episode,
                                        onClick = { onWatch("episode", episode.id) },
                                        onFocused = { focusedEpisodeId = episode.id },
                                    )
                                }
                            }
                            if (!story.isNullOrBlank()) {
                                Text(
                                    text = story,
                                    color = Ash,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = NavRailContentInset, end = 48.dp, top = 8.dp).widthIn(max = 640.dp),
                                )
                            }
                            }
                        }
                    }

                    if (current.detail.cast.isNotEmpty()) {
                        item(key = "cast") { CreditRail(heading = "Cast", credits = current.detail.cast) }
                    }
                    if (current.detail.crew.isNotEmpty()) {
                        item(key = "crew") { CreditRail(heading = "Crew", credits = current.detail.crew) }
                    }

                    if (current.moreLikeThis.isNotEmpty()) {
                        item(key = "more-like-this") {
                            Column {
                                SectionHeading(text = "More like this")
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
                                ) {
                                    items(current.moreLikeThis.distinctBy { it.id }, key = { it.id }) { title ->
                                        PosterCard(title = title, onClick = { onTitleClick(title.slug) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditRail(heading: String, credits: List<CreditSummary>) {
    Column {
        SectionHeading(text = heading)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
        ) {
            // A person credited twice with the same role (real TMDB data, confirmed
            // live: this crashed with "Key ... was already used") is a true
            // duplicate and collapses; a person credited twice with *different*
            // roles is legitimate and keeps both — hence keying on the pair rather
            // than personId alone, which would have silently dropped the second one.
            items(credits.distinctBy { it.personId to it.role }, key = { "${it.personId}:${it.role}" }) { credit ->
                PersonCard(credit = credit)
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        color = Bone,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = NavRailContentInset, bottom = 10.dp),
    )
}

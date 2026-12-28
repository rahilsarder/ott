package com.ott.tv.ui.player

import com.ott.tv.ui.player.components.formatTimestamp
import com.ott.tv.ui.player.components.LoadingSpinner
import com.ott.tv.ui.components.autoFocus
import com.ott.tv.ui.components.Pill
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import com.ott.tv.ui.player.components.ChannelStrip
import java.util.concurrent.atomic.AtomicLong
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.ui.player.components.NextEpisodePrompt
import com.ott.tv.ui.player.components.PlayerMenu
import com.ott.tv.ui.player.components.PlayerOverlay
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun PlayerScreen(
    onWatch: (kind: String, id: String) -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val subtitleDelayUs = remember { AtomicLong(0) }
    val player = remember { ExoPlayer.Builder(context, SubtitleDelayRenderersFactory(context, subtitleDelayUs)).build() }

    // Reads the player directly rather than the polled position/duration state below, so it is
    // exact at the moment it runs — including from onDispose, just before release().
    val reportPosition: () -> Unit = remember(player, viewModel) {
        {
            val durationMs = player.duration
            if (durationMs != C.TIME_UNSET && durationMs > 0) {
                viewModel.reportProgress((player.currentPosition / 1000).toInt(), (durationMs / 1000).toInt())
            }
        }
    }

    // The final save as the player goes away — Back, or "Play next episode" replacing this
    // entry. It must run before release(), while the position is still readable.
    DisposableEffect(Unit) {
        onDispose {
            reportPosition()
            player.release()
        }
    }

    // The remote's Home button (anything that backgrounds the app) stops this entry without
    // disposing it, so onDispose above never runs for it. On an in-app exit both may fire; the
    // server upserts, so the duplicate is harmless.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { reportPosition() }

    // Load a MediaItem whenever the session's manifest changes — either the very first load
    // (uses the server's startPositionSec to resume) or a re-mint (preserves wherever
    // playback actually is right now, not the original resume point).
    var hasLoadedOnce by remember { mutableStateOf(false) }
    val loadedSession = (state as? PlayerUiState.Loaded)?.session
    LaunchedEffect(loadedSession?.manifestUrl) {
        val session = loadedSession ?: return@LaunchedEffect
        val subtitleConfigs = session.subtitles.map { track ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(track.language)
                .setLabel(track.label)
                .build()
        }
        val mediaItem = MediaItem.Builder()
            .setUri(session.manifestUrl)
            .setSubtitleConfigurations(subtitleConfigs)
            .build()
        val startPositionMs = if (hasLoadedOnce) player.currentPosition else session.startPositionSec * 1000L
        player.setMediaItem(mediaItem, startPositionMs)
        player.prepare()
        player.playWhenReady = true
        hasLoadedOnce = true
    }

    // Polled position/duration/isPlaying for the overlay — ExoPlayer doesn't push these
    // continuously, so a lightweight 500ms tick drives the progress bar and next-episode timing.
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (isActive) {
            positionMs = player.currentPosition
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            isPlaying = player.isPlaying
            delay(500)
        }
    }

    // Heartbeat + re-mint on the same 15s tick, only while a session is loaded.
    LaunchedEffect(loadedSession != null) {
        if (loadedSession == null) return@LaunchedEffect
        while (isActive) {
            delay(15_000)
            if (player.isPlaying) {
                val posSec = (player.currentPosition / 1000).toInt()
                val durSec = (player.duration.takeIf { it != C.TIME_UNSET } ?: 0L).let { (it / 1000).toInt() }
                viewModel.reportProgress(posSec, durSec)
            }
            viewModel.remintIfNeeded()
        }
    }

    // Buffering: at the start, after a jump and on a stall. `jumpedToMs` names where a jump went.
    var buffering by remember { mutableStateOf(false) }
    var jumpedToMs by remember { mutableStateOf<Long?>(null) }
    var showSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(buffering) {
        // A short skip inside what is already downloaded should not flash a spinner.
        if (buffering) delay(300)
        showSpinner = buffering
    }

    // Player listener, added once for the player's lifetime.
    //
    // It used to also advance to the next episode on STATE_ENDED. That is deliberately gone:
    // the content does not carry reliable end timing, so the player must never move on by
    // itself — the viewer always chooses, via the next-episode prompt, which stays on screen
    // once an episode reaches its end. Reaching the end is still *recorded*, below.
    DisposableEffect(player) {
        var reportedStart = false
        val listener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) jumpedToMs = newPosition.positionMs
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) jumpedToMs = null
            }

            override fun onPlayerError(error: PlaybackException) {
                viewModel.onPlayerError(error.message ?: "Playback error")
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                when {
                    // Arrival: the first moment real playback starts, so a just-opened episode
                    // is on record even if the viewer leaves before the 15s tick.
                    isPlaying && !reportedStart -> {
                        reportedStart = true
                        reportPosition()
                    }
                    // A deliberate pause, or the very end. Buffering after a seek also turns
                    // isPlaying off, but with playWhenReady still on — skipped, or every
                    // skip-forward press would cost a request.
                    !isPlaying && (!player.playWhenReady || player.playbackState == Player.STATE_ENDED) ->
                        reportPosition()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    var playbackSpeed by remember(loadedSession?.id) { mutableStateOf(1f) }

    var selectedSubtitleIndex by remember(loadedSession?.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedSubtitleIndex, loadedSession?.id) {
        val session = loadedSession ?: return@LaunchedEffect
        val params = if (selectedSubtitleIndex == null) {
            player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else {
            val track = session.subtitles[selectedSubtitleIndex!!]
            player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setPreferredTextLanguage(track.language)
                .build()
        }
        player.trackSelectionParameters = params
    }

    var subtitleDelayMs by remember(loadedSession?.id) { mutableStateOf(0L) }
    LaunchedEffect(subtitleDelayMs, loadedSession?.id) {
        val us = subtitleDelayMs * 1000
        if (subtitleDelayUs.getAndSet(us) != us && player.playbackState != Player.STATE_IDLE) {
            // Lines already passed are thrown away; seeking in place loads them again.
            player.seekTo(player.currentPosition)
        }
    }

    val playPauseFocusRequester = remember { FocusRequester() }
    LaunchedEffect(loadedSession != null) {
        if (loadedSession != null) runCatching { playPauseFocusRequester.requestFocus() }
    }

    var openMenu by remember { mutableStateOf<PlayerMenu?>(null) }
    var channelsOpen by remember { mutableStateOf(false) }
    var nextEpisodeFocused by remember { mutableStateOf(false) }

    // Scrubbing the timeline. `scrub` is a pending move the viewer is still choosing; the video
    // only seeks when it is committed (700 ms after the last key, or at once on OK), so playback
    // carries on underneath meanwhile. Not for live streams, nor before a duration is known.
    val seekable = loadedSession != null && !loadedSession.isLive && durationMs > 0
    // Whether the timeline can hold focus is deliberately not tied to `durationMs`: a token re-mint
    // swaps the media item and the duration reads 0 for a moment, and removing the focused node
    // then would drop focus to the root with the timeline still believing it has it.
    val timelineFocusable = loadedSession != null && !loadedSession.isLive
    var scrub by remember(loadedSession?.id) { mutableStateOf<ScrubSession?>(null) }
    var scrubTargetMs by remember(loadedSession?.id) { mutableStateOf<Long?>(null) }
    var lastScrubKeyAt by remember { mutableStateOf(0L) }
    var timelineFocused by remember { mutableStateOf(false) }
    val timelineFocusRequester = remember { FocusRequester() }
    val commitScrub: () -> Unit = {
        scrub?.let {
            player.seekTo(it.targetMs)
            // The polled position below lags up to 500 ms, which would flash the old time on the
            // bar between the jump and the next poll.
            positionMs = it.targetMs
        }
        scrub = null
        scrubTargetMs = null
    }
    val cancelScrub: () -> Unit = {
        scrub = null
        scrubTargetMs = null
    }
    LaunchedEffect(lastScrubKeyAt) {
        if (scrub == null) return@LaunchedEffect
        delay(SCRUB_COMMIT_DELAY_MS)
        commitScrub()
    }

    // Controls auto-hide after 4s of inactivity, reappearing on any key press. While hidden,
    // the press that reveals them is consumed for that alone — it does not also seek or
    // toggle play/pause, matching the standard TV-player convention (Netflix, YouTube TV).
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }
    LaunchedEffect(interactionTick, openMenu, channelsOpen) {
        controlsVisible = true
        // Pinned open while a menu is up: the menus render inside the overlay, so letting the
        // timer run would fade out the very list the viewer is reading. Closing the menu
        // re-runs this effect, which restarts the 4s countdown from that moment.
        if (openMenu != null || channelsOpen) return@LaunchedEffect
        delay(4_000)
        controlsVisible = false
    }

    // onPreviewKeyEvent, not onKeyEvent: key events reach the *focused* node (the Play/Pause
    // button below) before they bubble up to an ancestor's onKeyEvent — by the time a plain
    // onKeyEvent here saw a Center press, the Button would already have handled it as a click.
    // onPreviewKeyEvent tunnels root-to-leaf, so this root Box sees every press first and can
    // genuinely swallow a "reveal" press before the focused control ever reacts to it.
    //
    // Seeking used to be a raw Left/Right shortcut handled right here, but now that the overlay
    // has real skip-back/skip-forward buttons, Left/Right need their ordinary job of moving
    // focus between the button row instead — so this handler no longer special-cases them, and
    // just resets the auto-hide timer like any other key.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // An open menu owns every key: Up/Down for its own row navigation, Back for its
                // own dismissOnBack. This Box is an ancestor of the menu and onPreviewKeyEvent
                // tunnels root-to-leaf, so without this the Up branch below would eat Up before
                // the menu ever saw it — and blank the menu along with the controls, which is
                // exactly what "only Down works, Up collapses everything" was.
                if (openMenu != null) return@onPreviewKeyEvent false
                // Back never gets swallowed for "revealing" — it must reach the NavHost so it can
                // pop back to the previous screen. Found live: with this check missing, a Back
                // press while controls were hidden only revealed them instead of exiting the
                // player. The one exception is a pending scrub: the first Back just cancels it
                // (no seek), and a second Back leaves the player as usual.
                if (event.key == Key.Back) {
                    if (scrub == null) return@onPreviewKeyEvent false
                    cancelScrub()
                    interactionTick++
                    return@onPreviewKeyEvent true
                }
                // On a live channel, Down brings up the other channels.
                if (event.key == Key.DirectionDown && loadedSession?.isLive == true) {
                    channelsOpen = true
                    return@onPreviewKeyEvent true
                }
                // Left/Right scrub the timeline — including while the controls are hidden, where
                // they open the controls straight into scrubbing. This is a deliberate exception
                // to "a press that reveals the controls does nothing else" below.
                if ((event.key == Key.DirectionLeft || event.key == Key.DirectionRight) &&
                    seekable && (!controlsVisible || timelineFocused)
                ) {
                    if (!controlsVisible) runCatching { timelineFocusRequester.requestFocus() }
                    interactionTick++
                    val session = scrub ?: ScrubSession(player.currentPosition, durationMs).also { scrub = it }
                    val eventTime = event.nativeKeyEvent.eventTime
                    session.onPress(
                        direction = if (event.key == Key.DirectionLeft) -1 else 1,
                        isRepeat = event.nativeKeyEvent.repeatCount > 0,
                        nowMs = eventTime,
                    )
                    scrubTargetMs = session.targetMs
                    lastScrubKeyAt = eventTime
                    return@onPreviewKeyEvent true
                }
                // Any other key settles a pending scrub first. OK on the timeline is the "go now"
                // key, so it is spent on that alone.
                if (scrub != null) {
                    commitScrub()
                    if (timelineFocused && (event.key == Key.DirectionCenter || event.key == Key.Enter)) {
                        return@onPreviewKeyEvent true
                    }
                }
                // The prompt stays visible after the controls fade, so an OK press aimed at it
                // has to reach it rather than being spent revealing chrome the viewer did not
                // ask for. Scoped to OK only: arrow keys still reveal the controls first, so
                // navigating away from the prompt never lands focus on an invisible button.
                if (nextEpisodeFocused &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    return@onPreviewKeyEvent false
                }
                if (!controlsVisible) {
                    interactionTick++
                    return@onPreviewKeyEvent true
                }
                // OK on the focused timeline (nothing pending) is play/pause.
                if (timelineFocused && (event.key == Key.DirectionCenter || event.key == Key.Enter)) {
                    if (player.isPlaying) player.pause() else player.play()
                    interactionTick++
                    return@onPreviewKeyEvent true
                }
                // Up from the buttons climbs to the timeline; Up from the timeline (or anywhere
                // when there is nothing to scrub) dismisses the controls on demand. Dismissing
                // deliberately does not bump interactionTick: that would re-trigger the auto-hide
                // effect, which starts by setting controlsVisible = true and would undo this.
                if (event.key == Key.DirectionUp) {
                    if (seekable && !timelineFocused) {
                        runCatching { timelineFocusRequester.requestFocus() }
                        interactionTick++
                    } else {
                        controlsVisible = false
                    }
                    return@onPreviewKeyEvent true
                }
                // Down from the timeline drops back to Play/Pause.
                if (timelineFocused && event.key == Key.DirectionDown) {
                    runCatching { playPauseFocusRequester.requestFocus() }
                    interactionTick++
                    return@onPreviewKeyEvent true
                }
                interactionTick++
                false
            },
    ) {
        AndroidView(
            factory = {
                PlayerView(context).apply {
                    useController = false
                    this.player = player
                }
            },
            // Subtitle lines move up out of the way while the controls are showing.
            update = { it.subtitleView?.setBottomPaddingFraction(if (controlsVisible) 0.14f else 0.08f) },
            modifier = Modifier.fillMaxSize(),
        )

        if (showSpinner && state is PlayerUiState.Loaded) {
            val jump = jumpedToMs?.takeIf { loadedSession?.isLive == false }
            LoadingSpinner(
                label = jump?.let { "Loading ${formatTimestamp(it)}" } ?: "Loading",
                modifier = Modifier.align(Alignment.Center),
            )
        }

        when (val current = state) {
            is PlayerUiState.Loading -> PlayerLoading()
            is PlayerUiState.Error -> {
                PlayerError(
                    message = current.message,
                    onRetry = viewModel::load,
                    onChannels = if (viewModel.kind == "channel") ({ channelsOpen = true }) else null,
                )
                if (channelsOpen) {
                    ChannelStrip(
                        currentChannelId = viewModel.id,
                        onSelect = { id ->
                            channelsOpen = false
                            onWatch("channel", id)
                        },
                        onDismiss = { channelsOpen = false },
                    )
                }
            }
            is PlayerUiState.Loaded -> {
                val showNextEpisode = viewModel.shouldShowNextEpisodePrompt(
                    (positionMs / 1000).toInt(),
                    (durationMs / 1000).toInt(),
                )

                // Always composed — never conditionally removed — so the Play/Pause button
                // stays focused and mounted even while "hidden". If it were wrapped in
                // if (controlsVisible) instead, hiding it would leave nothing focused at all,
                // and the onPreviewKeyEvent above would have no focused node to tunnel through,
                // silently breaking "press anything to reveal controls". alpha(0f) hides it
                // visually while keeping focus and input routing intact; onPreviewKeyEvent
                // already consumes every key while hidden, so the invisible button can't be
                // accidentally triggered either.
                PlayerOverlay(
                    session = current.session,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    subtitleTracks = current.session.subtitles,
                    selectedSubtitleIndex = selectedSubtitleIndex,
                    playbackSpeed = playbackSpeed,
                    openMenu = openMenu,
                    subtitleDelayMs = subtitleDelayMs,
                    onNudgeSubtitle = { subtitleDelayMs = nudgeSubtitleDelay(subtitleDelayMs, it) },
                    playPauseFocusRequester = playPauseFocusRequester,
                    onMenuChange = { openMenu = it },
                    onOpenChannels = { channelsOpen = true },
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                    onSkipBack = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                    onSkipForward = { player.seekTo(player.currentPosition + 10_000) },
                    onSelectSubtitle = { selectedSubtitleIndex = it },
                    onSelectSpeed = { speed ->
                        player.setPlaybackSpeed(speed)
                        playbackSpeed = speed
                    },
                    scrubTargetMs = scrubTargetMs,
                    seekable = timelineFocusable,
                    timelineFocusRequester = timelineFocusRequester,
                    onTimelineFocusChanged = { timelineFocused = it },
                    modifier = Modifier.alpha(if (controlsVisible) 1f else 0f),
                )

                if (channelsOpen) {
                    ChannelStrip(
                        currentChannelId = current.session.id,
                        onSelect = { id ->
                            channelsOpen = false
                            onWatch("channel", id)
                        },
                        onDismiss = { channelsOpen = false },
                    )
                }

                // Sibling of the overlay rather than a child of it, and so deliberately outside
                // that alpha: the prompt has to stay on screen once the controls fade, which is
                // the state the viewer is actually in while watching.
                if (showNextEpisode) {
                    val next = EpisodeCatalog.find(current.session.nextEpisodeId)
                    NextEpisodePrompt(
                        stillUrl = next?.stillUrl ?: current.session.backdropUrl,
                        episodeName = next?.let { "${it.number}. ${it.name}" },
                        onPlay = { current.session.nextEpisodeId?.let { onWatch("episode", it) } },
                        onFocusChanged = { nextEpisodeFocused = it },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 32.dp, bottom = 66.dp),
                    )
                }

                // The prompt takes focus as it arrives, so bring the controls back up with it —
                // otherwise focus would jump to something invisible. They fade again on the
                // normal 4s timer while the prompt stays put. On the way back out (a seek
                // backwards out of the credits window) focus would be left on a node that no
                // longer exists, so it is handed back to Play/Pause.
                var promptWasShown by remember { mutableStateOf(false) }
                LaunchedEffect(showNextEpisode) {
                    if (showNextEpisode) {
                        promptWasShown = true
                        interactionTick++
                    } else if (promptWasShown) {
                        promptWasShown = false
                        nextEpisodeFocused = false
                        runCatching { playPauseFocusRequester.requestFocus() }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LoadingSpinner(label = "Loading")
    }
}

@Composable
private fun PlayerError(message: String, onRetry: () -> Unit, onChannels: (() -> Unit)?) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text = "Couldn't play this", color = Bone, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(text = message, color = Ash, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(text = "Try again", onClick = onRetry, modifier = Modifier.autoFocus())
                onChannels?.let { Pill(text = "Other channels", onClick = it) }
            }
        }
    }
}

# Android TV Player — Design Spec

**Milestone:** 4 (follows Milestone 3, Title Detail, complete and verified on-device)

## Context

Every Play button in the app — Home's hero, Title Detail's hero, and each episode card — already navigates to `watch/{kind}/{id}`, currently rendered by a minimal `PlayerStubScreen` that just shows "Would play {kind} {id}". This milestone replaces that stub with real HLS video playback via Media3/ExoPlayer (already a dependency, declared but entirely unused since Milestone 1). Modeled on the web app's player (`apps/web/src/app/watch/[kind]/[id]/page.tsx` + `VideoPlayer.tsx`), adapted for D-pad/remote control instead of mouse/keyboard.

## Scope

Core playback: play/pause, D-pad seek (±10s, matching the web player's skip buttons — no drag-scrub, since that's inherently mouse-only), resume from position, a 15s progress heartbeat to the server, subtitle track selection, and a next-episode prompt for series. Quality selection and a playback-speed menu are explicitly out of scope — both are uncommon in TV remote UX, and Auto ABR (adaptive bitrate) is the TV norm regardless.

## Data flow

**New model**, `data/model/PlaybackModels.kt`, mirroring `packages/shared/src/playback.ts` exactly:

```kotlin
@Serializable
data class PlaybackTrack(val label: String, val language: String, val url: String)

@Serializable
data class PlaybackSession(
    val kind: String,
    val id: String,
    val manifestUrl: String,
    val isLive: Boolean,
    val expiresAt: Long,
    val startPositionSec: Int,
    val durationSec: Int? = null,
    val title: String,
    val subtitle: String? = null,
    val backdropUrl: String? = null,
    val subtitles: List<PlaybackTrack> = emptyList(),
    val nextEpisodeId: String? = null,
    val creditsLeadSec: Int? = null,
)
```

**New API call**: `ApiService.createPlaybackSession(kind: String, id: String): PlaybackSession` → `POST playback/{kind}/{id}` (public endpoint — confirmed no auth required server-side, though the existing `AuthInterceptor` still attaches a token when present, which is what lets the server resolve `startPositionSec` for a signed-in profile). Also `ApiService.reportProgress(body: HeartbeatRequest)` → `POST progress` (profile-authenticated, matches the existing watchlist/detail endpoints' auth pattern), with:

```kotlin
@Serializable
data class HeartbeatRequest(val kind: String, val id: String, val positionSec: Int, val durationSec: Int)
```

**`PlayerViewModel`** (new, Hilt), reading `kind`/`id` from `SavedStateHandle` exactly like `TitleDetailViewModel` reads `slug`:

```kotlin
sealed interface PlayerUiState {
    data object Loading : PlayerUiState
    data class Loaded(val session: PlaybackSession) : PlayerUiState
    data class Error(val message: String) : PlayerUiState
}
```

Owns the actual `ExoPlayer` instance (created once, released in `onCleared()`) and three background behaviors, all started once the session loads:

1. **Progress heartbeat** — every 15s while `player.isPlaying`, `POST /progress` with the current `kind`/`id`/position/duration (skipped entirely when `session.isLive`, matching the web player's live-stream exclusion). One final heartbeat fires from `onCleared()` so leaving the screen captures the last position, mirroring the web player's unmount/`pagehide` behavior.
2. **Session re-mint** — piggybacked on the same 15s heartbeat tick rather than a second timer: each tick also checks `session.expiresAt - System.currentTimeMillis() < 60_000` (a 60s safety margin); when true, re-calls `createPlaybackSession` and calls `player.setMediaItem(newItem, currentPositionMs)` + `prepare()` with the new `manifestUrl`, preserving position. This is a manifest swap, not a seamless splice — a brief rebuffer is expected and acceptable, since the alternative (playback simply halting when the old token expires) is worse. A failed re-mint is logged, not surfaced as an error — the current manifest is still valid until it actually expires, so a transient network blip shouldn't interrupt someone 90 minutes into a movie.
3. **Next-episode timing** — a derived state comparing `duration - position` against `session.creditsLeadSec`, falling back to 60 seconds when the server sends `null` (matching the web player's own `DEFAULT_CREDITS_LEAD_SEC` default), driving whether the next-episode prompt is shown.

## Screen layout

`PlayerScreen.kt` (replaces `PlayerStubScreen.kt`): an `AndroidView` wrapping a bare Media3 `PlayerView` with `useController = false` (used purely as a decode/render surface — no default control skin), full-bleed behind a Compose overlay:

- **Overlay auto-hide**: visible by default, hides after ~4s of D-pad inactivity, reappears on any key press. If the overlay was hidden, the press that reveals it is consumed only for that (no seek/pause fires on the same press) — the next press performs its actual action. This is the standard TV-player convention (Netflix, YouTube TV) and prevents "waking" the controls from also accidentally triggering a seek.
- **Overlay contents**: `session.title` + `session.subtitle` (top-left, e.g. show name + "S1 E4 · Episode name"), a play/pause button (center, gets initial D-pad focus), a non-interactive progress bar (position/duration, brass fill matching the rest of the app's progress-bar treatment), and a subtitle-track button that opens a small focusable list ("Off" + each `PlaybackTrack.label`).
- **Seek**: D-pad Left/Right while the overlay is visible skip −10s/+10s; ExoPlayer's `seekTo`. Repeated presses accumulate naturally.
- **Resume**: once `Player.STATE_READY` fires for the first time, seek to `session.startPositionSec`.
- **Next-episode prompt**: a small card, bottom-right, appearing once `duration - position <= creditsLeadSec` (series only, i.e. `session.nextEpisodeId != null`). Contains "Next episode" + the episode's own title and a focusable "Play now" button that navigates to `watch/episode/{nextEpisodeId}` immediately. If untouched, the current episode simply auto-advances to the same route on `Player.STATE_ENDED` — no separate dismiss action needed, since letting it play through already behaves like dismissal.
- **Back button**: always exits the player (pops the nav back stack) back to wherever it was opened from — Home, Title Detail, or another episode. No double-back-to-dismiss-controls-first behavior.
- **Loading**: a centered spinner while `createPlaybackSession` is in flight — no skeleton, since there's no layout shape worth previewing before a session exists.
- **Error**: the same focused-retry pattern as `HomeError`/`TitleDetailError` — message + a focused "Try again" button — covering both a session-fetch failure and a hard ExoPlayer playback error (manifest fetch failure, unsupported stream, etc., surfaced via `Player.Listener.onPlayerError`).

## Subtitles

`session.subtitles` (`PlaybackTrack{label, language, url}`, pre-converted `.vtt` files) are attached to the `MediaItem` as `subtitleConfigurations` (Media3's side-loaded external-subtitle support, MIME type `text/vtt`). The subtitle-track button's list ("Off" + each track) drives which one is the active/preferred text track via the player's track-selection parameters — selecting a track re-applies `TrackSelectionParameters` with that track's language preferred and forced, "Off" clears text-track preference entirely.

## Focus & interaction

- Initial D-pad focus lands on the play/pause button once the session loads.
- Up/Down between overlay rows (transport controls ↔ subtitle button) follows normal Compose focus order — no custom key handling needed beyond what Left/Right/Center already do for seek/play-pause, consistent with how every other screen in this app relies on default Compose directional focus except where a specific bug required overriding it (documented precedent: `MainScaffold`'s explicit `onKeyEvent` for the nav-rail-close case).
- Subtitle-track list, when open, is itself a small focusable list (Down/Up to move, Center to select, Back to close the list without changing selection).

## Testing

Unit tests for `PlayerViewModel`: `Loading` → `Loaded`/`Error` transitions (mirroring `TitleDetailViewModelTest`'s pattern with a fake `ApiService`), the heartbeat payload's exact shape, the heartbeat being skipped for `isLive` sessions, and the re-mint trigger condition (near-`expiresAt` triggers a re-fetch; comfortably-valid does not). No instrumented/Compose UI tests, and no attempt to unit-test `ExoPlayer` itself — it's a real player instance, not something to fake; playback correctness is verified live on the Mi Box, matching how every milestone so far has actually been proven correct rather than assumed from code review.

## Deviations from a literal web port

- No drag-scrub bar (mouse-only interaction) — replaced with discrete ±10s D-pad skip, matching the web player's own skip buttons rather than its scrub bar.
- No volume slider or mute button — Android TV remotes control volume at the OS/HDMI-CEC level; a software volume UI has no TV equivalent and would just duplicate hardware behavior.
- No fullscreen toggle — the TV player is always fullscreen; there is no windowed mode to toggle out of.
- No playback-speed menu or manual quality selection (see Scope).
- No client-side localStorage progress fallback for anonymous viewers — same reasoning as Title Detail: the TV app requires a signed-in, profile-selected session to reach any screen at all, so server-side progress is always authoritative.
- No keyboard shortcuts section (space/k/arrows/m/f/Escape) — those map to D-pad Center/Left/Right/Back, already covered above; there is no separate keyboard on a TV remote.

# Mobile player gestures — design

**Date:** 2026-12-07 · **Status:** approved in conversation ("Looks good. Give the full plan") · **Builds on:** `docs/superpowers/specs/2026-11-30-android-app-design.md`

## Intent

Make watching on a phone feel like YouTube. The Android app (`apps/mobile`) has no player of its own: it shows the
website's player (`apps/web/src/components/player/VideoPlayer.tsx` + `PlayerControls.tsx`). Today that player is built
for a mouse: a tap toggles play/pause, the scrubber's handle only appears on hover, there is no way to change speed or
volume without opening menus, and series have no quick way to step between episodes. The user asked for:

1. Double-tap the left/right part of the screen to jump back/forward; tap-and-hold plays at 2× until released.
2. Timeline scrubbing that is clearly highlighted while dragging.
3. Vertical swipe on the right side = volume, on the left side = brightness.
4. Previous / next episode buttons in the bottom control bar.

## Goals

- All four, on touchscreens, in the web player — so phone browsers get them too, except (3) which is app-only.
- Volume and brightness behave like YouTube: real phone media volume, real screen brightness (approach A, chosen by the user).
- Nothing changes for desktop mouse/keyboard users except the scrubber improvement (2) and the episode buttons (4).

## Non-goals

- Horizontal swipe-to-seek, pinch-to-zoom, thumbnail previews on the timeline (no sprite sheets exist).
- Any change to the TV app (native Kotlin player; it ignores the new API field — `Json { ignoreUnknownKeys = true }`).
- iOS.

## Anti-goals (would be a failure even if it "works")

- A double-tap that pauses first and then seeks (single tap must wait to see if a second tap follows).
- Swipes that fight Android's back gesture or the notification pull-down.
- A 2× hold that leaves the video at 2× (or playing) after release.
- Volume/brightness swipes that half-work in a browser (they are simply off there).
- Re-loading the HLS stream dozens of times during one scrub drag.

## Constraints (verified)

- A web page cannot change screen brightness, and can only attenuate `video.volume` below the phone's media volume.
  Real control needs native code → a new APK for customers. Old APKs and browsers must degrade cleanly.
- Capacitor 8 injects its bridge (`window.Capacitor`) into the configured `server.url` origin via
  `WebViewCompat.addDocumentStartJavaScript` (`Bridge.loadWebView`), so box pages can call native plugins through
  `window.Capacitor.nativePromise(plugin, method, options)` and check `window.Capacitor.isPluginAvailable(name)` —
  no `@capacitor/core` dependency needed in `apps/web`.
- Local plugins are registered in `MainActivity` with `registerPlugin(X.class)` **before** `super.onCreate`.
- The API only computes `nextEpisodeId` (`PlaybackService.findNextEpisodeId`); a previous-episode lookup must be added.
- `apps/web` has no test runner today; the API uses Vitest `^3.0.7`.
- The watch page renders `<VideoPlayer session={session} />` without a `key`, and VideoPlayer seeds its state from
  `useState(initial)` — switching episodes must force a fresh player.

## Approaches considered (for volume/brightness)

| | Approach | Trade-off |
|---|---|---|
| **A (picked)** | Native Capacitor plugin in the app; swipes off in browsers / old APKs | Real volume + brightness like YouTube; needs a new APK |
| B | Web only: `video.volume` + a dark overlay for "brightness" | No new APK, but volume can only go down and brightness can only dim |
| C | A in the app, B in browsers | Most code; browser half feels broken |

The user picked **A**.

## Behaviour (decided in conversation; "my call" items were proposed by Opus and accepted)

Touch only (`pointerType === 'touch'`); mouse keeps today's click-to-play/pause.

**Zones.** Left 40 % / centre 20 % / right 40 % of the player width. A 24 px strip at the left/right edges and a 48 px
strip at the top are ignored so Android's back gesture and notification pull keep working. Taps on visible control bars
go to the controls, not the gesture layer.

**Single tap** (my call): toggles the controls. Fires only after the double-tap window (300 ms) passes without a second
tap. On live channels it fires immediately (no seeking there, so nothing to wait for).

**Double-tap** left/right: seek −/+10 s (same as the existing buttons). Further single taps on the same side within
700 ms of the last one each add another 10 s (YouTube streak). A ripple on that side shows the running total
("◀◀ 30 s"). Centre double-tap = just toggles controls. Disabled on live.

**Tap-and-hold** (anywhere on the gesture layer): finger down ~500 ms without moving > 12 px → 2× with a "2× ▶▶" pill
top-centre; controls hidden while held. Release restores the previous speed (e.g. 1.5× if set from the menu) and the
previous play state (if it was paused, holding plays and release pauses again). Once 2× is active, finger movement is
ignored until release. Disabled on live.

**Vertical swipe** (app only, when the native plugin is present): movement > 12 px that is mostly vertical. Left half
→ brightness, right half → volume. Full range = 60 % of the player height. A vertical level meter shows on that side
while swiping. Volume is the phone's media volume (`STREAM_MUSIC`, no system volume panel); brightness is the app
window's brightness and is reset to the system default when the player unmounts (my call). Devices with fixed volume
report it and the volume swipe stays off.

**Scrubbing** (my call): while a finger (or mouse) is on the timeline, the bar thickens (4 → 8 px), a round handle
shows, and a time bubble follows the finger. The video seeks once, on release. The controls do not auto-hide during a
scrub.

**Previous / next episode** buttons in the bottom bar, episodes only, crossing season boundaries. Greyed out at the
first/last episode. Navigation uses the same `router.replace('/watch/episode/<id>')` as the existing
`NextEpisodeCard`; the existing unmount heartbeat saves the position. The watch page keys `VideoPlayer` by
`kind:id` so the new episode always gets a fresh player.

```
 ←  Breaking Bad · S1 E3                        2× ▶▶
 ☀ ▮                                            ▮ 🔊
 ☀ ▮        ◀◀ 10s                              ▮
──────────────●━━━━━━━━━━━━━━━━━━━━━━━  [ 12:41 ]
 ▶  ⏮  ⏭  🔊  12:41 / 47:02            CC  ⚙  ⛶
```

## Design

**API / shared.** `PlaybackSession.previousEpisodeId: string | null`. Episode-neighbour lookups move into
`apps/api/src/playback/episode-neighbours.ts` (`findNextEpisodeId`, `findPreviousEpisodeId`, each taking the Prisma
client) so they are unit-testable; movies and channels return `null`.

**Native (apps/mobile).** `DeviceControlsPlugin` (`@CapacitorPlugin(name = "DeviceControls")`) with `getState`,
`setVolume({value})`, `setBrightness({value})`, `resetBrightness()`; values are 0..1. Registered in `MainActivity`.

**Web.**
- `lib/player-gestures.ts` — a pure, DOM-free gesture recogniser (pointer events + time in, intents out). All timing
  rules above live here and are unit-tested with fake time.
- `lib/native-device.ts` — thin wrapper over `window.Capacitor` (null when unavailable) plus a "latest value wins"
  sender so a swipe never queues dozens of native calls.
- `lib/scrub.ts` — pointer-x → time maths.
- `components/player/GestureLayer.tsx` — the touch layer between the video and the controls; renders the ripple, the
  2× pill and the level meters; forwards mouse clicks to play/pause so desktop is unchanged.
- `PlayerControls.tsx` — highlighted scrubber, previous/next buttons.
- `VideoPlayer.tsx` — wires intents to `seekBy`, playback rate, controls visibility, native volume/brightness.
- Vitest added to `apps/web` (node environment, pure modules only).

## Left to the builder

Exact Tailwind classes and icon paths, ripple/meter animation details, and the split of state inside the React
components — within the behaviour above.

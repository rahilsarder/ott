# TV Bug-Fix Round 2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix the three defects left after the first bug-fix round: popup menu rows that shove their own text off the left edge when focused, the player swallowing D-pad Up (and blanking the overlay) while a menu is open, and a next-episode prompt that arrives silently and disappears with the controls.

**Architecture:** Three independent fixes. Two of them are one-line-class changes to shared components, and one is a small extraction. The first neutralises tv-material3's focus *scale* animation on full-width rows. The second hoists the player's menu-open state up to `PlayerScreen` so its root key handler can stand down while a menu owns the D-pad. The third lifts the next-episode prompt out of the overlay's fade layer into its own composable with an entrance animation and its own focus handling.

**Tech Stack:** Kotlin, Jetpack Compose for TV (`androidx.tv:tv-material3` 1.0.0), Media3/ExoPlayer, Hilt. Physical Xiaomi Mi Box 3 over `adb` for all UI verification.

---

## Global Constraints

- **Working directory is `apps/tv`.** All paths below are relative to the repo root; Gradle runs from `apps/tv`.
- **`export JAVA_HOME=/opt/homebrew/opt/openjdk@17` before every Gradle command.** The machine's default `java` is 1.8 and Gradle fails at configuration time with an unhelpful "Could not resolve com.android.tools.build:gradle:8.6.1" variant error without it.
- **`adb` is not on PATH.** Use `/Users/rahil/Library/Android/sdk/platform-tools/adb`. Device is `192.168.10.180:5555`. It drops off the network when idle — run `adb connect 192.168.10.180:5555` and `adb -s … shell input keyevent KEYCODE_WAKEUP` before a verification pass, and re-check `adb devices` if a command reports "device not found".
- **Work directly on `main`.** No worktree — this repo needs a live working tree for `adb` hardware-in-the-loop testing. This is the established convention for this project.
- **Do not commit `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/NetworkConfig.kt`.** It holds the machine-specific API base URL and is deliberately left modified in the working tree. `apps/tv/app/src/debug/` is likewise untracked and pre-existing — leave both alone.
- **No Compose UI tests exist.** `app/src/` has only `debug`, `main`, and `test` — there is no `androidTest` source set, and adding one is out of scope. Every behaviour in this plan is a focus/render behaviour that only reproduces on a real TV with a real D-pad, so each task's gate is: compile clean → `:app:testDebugUnitTest` still green (regression guard only) → verify on the device. Do not invent JVM unit tests for these; there is nothing meaningful to assert without a device.
- **Commit trailer:** end each commit message with the `Co-Authored-By:` line configured for the session doing the implementation. (The user switches models between planning and implementation, so it is deliberately not hard-coded here.)
- **Theme colours** already exist in `com.ott.tv.ui.theme`: `Night`, `Night2`, `Night3`, `Bone`, `Ash`, `Brass`, `BrassHot`. Do not introduce new colour values.

### Two hard-won rules this codebase already follows — keep following them

1. **A tv-material3 `Surface` paints its own container colour per interaction state, over anything a `Modifier.background()` drew underneath.** Always pass explicit `colors = ClickableSurfaceDefaults.colors(...)` with named arguments, and let `Text` inherit `contentColor` instead of hard-coding one.
2. **`FocusRequester.requestFocus()` returning without throwing does *not* mean focus landed.** It was confirmed live that it reports success while real focus stays where it was. Where focus must land, verify it against an `onFocusChanged` callback and retry per frame — `NavigableMenu` already does exactly this and is the reference implementation.

### The `hasFocus` vs `isFocused` trap

`Modifier.onFocusChanged` placed on the *outside* of a tv-material3 `Surface` observes a node **above** the Surface's internal focusable. So when the Surface is focused you get `isFocused = false, hasFocus = true`. This was captured verbatim from device logcat during the last round:

```
D/NavigableMenuDebug: dialog Surface onFocusChanged: isFocused=false hasFocus=true
```

**Any `onFocusChanged` attached to a `Surface` via its `modifier` parameter must read `it.hasFocus`, not `it.isFocused`.** Reading `isFocused` there silently never fires, which will break both the retry loop and the key routing in Task 3.

---

## Root Cause Findings

All three were traced to source before this plan was written. Do not re-investigate; implement.

### Findings A — "text pushes left when highlighted" (covers bug 1's text symptom and bug 3 entirely)

`ClickableSurfaceDefaults.scale()` defaults `focusedScale` to **1.1f**. Verified from the library bytecode:

```
$ javap -c -p -cp tv-material-1.0.0-runtime.jar androidx.tv.material3.ClickableSurfaceDefaults
  public static androidx.tv.material3.ClickableSurfaceScale scale$default(...)
      16: ldc  #217   // float 1.1f
```

`MenuRow` (`ui/components/NavigableMenu.kt`) renders each row as a `Surface` with `Modifier.fillMaxWidth()` inside `NavigableMenu`'s clipped, rounded dialog. On focus the row scales 1.1× about its centre. Scale is a draw-time transform, so a ~1700px-wide row grows ~85px past each edge, dragging its left-aligned label ~85px to the left — out past the dialog's clip bounds, where it is cut off.

Device screenshots from the last round match that arithmetic exactly:

| Menu | Label | Rendered while focused |
|---|---|---|
| Browse → Genre | `Thriller (4119)` | `ller (4119)` |
| Player → Speed | `1.25x` | `5x` |
| Browse → Genre | `All` | *(empty Brass bar — the whole label is off-edge)* |

`MenuRow` has **8 call sites** — 5 in `ui/browse/BrowseScreen.kt` (genre, language, sort) and 3 in `ui/player/components/PlayerOverlay.kt` (subtitles, speed). Fixing the component fixes bug 1's text symptom and bug 3 in one change.

The 1.1× scale is correct and desirable for free-standing, centre-aligned focusables (`PosterCard`, `EpisodeCard`, the `FilterBar` chips, season chips) — they grow into empty space and clip nothing. **Only the full-width menu rows are broken. Do not remove scale anywhere else.**

### Findings B — "Up collapses everything" (bug 1's navigation symptom)

`PlayerScreen`'s root `Box` carries `onPreviewKeyEvent`, which tunnels **root → leaf**. That root is an ancestor of the open menu, so it sees every press first. Its Up-to-hide branch is:

```kotlin
if (event.key == Key.DirectionUp) {
    controlsVisible = false
    return@onPreviewKeyEvent true   // consumed — never reaches the menu
}
```

Two consequences, both exactly as reported:

- **Up never reaches the menu**, so only Down works (Down falls through the handler's final `interactionTick++; false`).
- **`controlsVisible = false` blanks the menu too.** `PlayerScreen` passes `modifier = Modifier.alpha(if (controlsVisible) 1f else 0f)` to `PlayerOverlay`, and both menus render *inside* `PlayerOverlay`'s root Box — so the menu fades out with the controls. That is the "everything collapses".

There is a third, quieter instance of the same bug: the 4-second auto-hide timer keeps running while a menu is open, so pausing for 4s to read a subtitle list blanks it.

`PlayerScreen` cannot fix this without knowing a menu is open, and that state currently lives privately inside `PlayerOverlay` (`subtitleMenuOpen`, `speedMenuOpen`). It has to be hoisted.

### Findings C — the next-episode prompt (bug 2)

`PlayerOverlay.kt:249-263` already places the prompt at `Alignment.BottomEnd`, so the position is right. What is wrong:

- It is **inside `PlayerOverlay`'s alpha-gated Box**, so it is invisible whenever the controls are hidden — i.e. during exactly the fullscreen viewing the user describes.
- It has **no entrance treatment at all** — it just appears. Hence "comes without any alert".
- It uses `.clip(...).background(Night2)` under a `Surface`, which violates rule 1 above (the Surface overpaints it per state).
- It is never focused, so even when visible there is no way to activate it without hunting for it with the D-pad.

Timing context from `PlayerViewModel.shouldShowNextEpisodePrompt`: the prompt shows only for the final `creditsLeadSec` (default **60s**) of an episode, and only when `session.nextEpisodeId != null`. Movies never see it.

**Design decision — confirmed with the user, do not reinterpret it.** Advancing to the next episode is **always a manual act**. Specifically:

- The 2-second left-to-right fill is an **entrance animation on the pill, not a countdown**. When it finishes, the pill is simply filled and clickable. Nothing happens on its own.
- **The existing end-of-episode auto-advance must be removed.** `PlayerScreen`'s `Player.Listener` currently calls `onWatch("episode", …)` on `Player.STATE_ENDED`, which skips to the next episode by itself. The user's words: *"I don't want the player to auto skip to next episode as we don't have exact timing for all the contents. Viewer will always manually do so."* Task 3 Step 5 deletes it.

After this round there is exactly one route to the next episode: the viewer pressing OK on the prompt. When an episode reaches its end the player stops there and waits, with the prompt still on screen (`shouldShowNextEpisodePrompt` stays true at the end, since `durationSec - positionSec` is 0, which is `<= leadSec`).

### Not in scope

Dismissing a filter menu with **Back** (rather than picking a row) drops focus to the nav rail instead of the filter chip. It was found during the last round's regression pass, offered to the user, and not picked up. Leave it alone — do not fold it into these tasks.

---

## File Structure

| File | Change | Responsible for |
|---|---|---|
| `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/NavigableMenu.kt` | Modify `MenuRow` | Popup row visuals — fixes bugs 1 (text) and 3 |
| `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt` | Modify | Add `PlayerMenu` enum, take menu state as a parameter, later drop the old prompt |
| `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt` | Modify | Own menu state + prompt state, route D-pad keys correctly |
| `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/NextEpisodePrompt.kt` | **Create** | The persistent, self-animating, self-focusing next-episode button |

---

## Task 1: Stop focused menu rows from scaling their label off-screen

Fixes bug 1's text symptom and all of bug 3. Smallest, highest-confidence change — do it first so the menus are readable while testing Task 2.

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/NavigableMenu.kt` (the `MenuRow` composable, currently at the bottom of the file)

**Interfaces:**
- Consumes: nothing.
- Produces: no signature change. `MenuRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier)` stays exactly as it is — all 8 call sites are untouched.

- [ ] **Step 1: Add the `scale` argument to `MenuRow`'s Surface**

In `MenuRow`, add a `scale` argument immediately after the existing `colors` argument. The full composable after the edit:

```kotlin
@Composable
fun MenuRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        // Explicit colors, not Modifier.background(): a tv-material3 Surface paints its own
        // container color per interaction state over anything a modifier drew, and its default
        // focused container is a near-white inverseSurface — which is what turned a focused row
        // into a blank light bar with unreadable text.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) Night3 else Color.Transparent,
            contentColor = if (selected) Bone else Ash,
            focusedContainerColor = Brass,
            focusedContentColor = Night,
            pressedContainerColor = Brass,
            pressedContentColor = Night,
        ),
        // No focus scale. tv-material3 defaults focusedScale to 1.1f, which is right for a
        // free-standing card but wrong for a full-width row: scale is a draw-time transform
        // about the centre, so a row this wide grows ~85px past each edge of the menu and drags
        // its left-aligned label out past the dialog's clip bounds. Confirmed live — a focused
        // "Thriller (4119)" rendered as "ller (4119)", and a focused "All" vanished entirely.
        // The Brass container already signals focus perfectly well without it.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp)),
    ) {
        // No explicit color: it inherits contentColor from the Surface, so it stays legible in
        // every state.
        Text(text = label, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
    }
}
```

No new imports are needed — `ClickableSurfaceDefaults` is already imported in this file.

- [ ] **Step 2: Compile**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:compileDebugKotlin --console=plain
```
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Run the unit suite as a regression guard**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:testDebugUnitTest --console=plain
```
Expected: `BUILD SUCCESSFUL`. (These tests cover view models only; they cannot see this change. They are here to prove nothing else broke.)

- [ ] **Step 4: Build, install, and verify on the device**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:assembleDebug --console=plain
ADB=/Users/rahil/Library/Android/sdk/platform-tools/adb
$ADB connect 192.168.10.180:5555
$ADB -s 192.168.10.180:5555 install -r app/build/outputs/apk/debug/app-debug.apk
$ADB -s 192.168.10.180:5555 shell input keyevent KEYCODE_WAKEUP
$ADB -s 192.168.10.180:5555 shell am force-stop com.ott.tv
$ADB -s 192.168.10.180:5555 shell am start -n com.ott.tv/.MainActivity
```

Wait ~7 seconds for the home screen to finish loading before sending any key (the live API at `revera.ihub.live` is slow, and keys sent during "Loading…" go nowhere and will make you misread the result).

Then verify all four menus, screenshotting each with
`$ADB -s 192.168.10.180:5555 exec-out screencap -p > /tmp/check.png`:

1. **Movies → Genre menu** — open it, press Down twice. Every row, focused or not, must show its complete label. The focused row must be a Brass bar **with legible dark text in it**, not an empty bar and not a truncated label.
2. **Movies → Language menu** and **Movies → Sort menu** — same check.
3. **Player → Speed menu** — play any title, navigate right to the speed button, open it, press Down. `1.25x` must read `1.25x`, not `5x`.

To read fine text detail, crop and upscale the screenshot rather than squinting at the full frame:

```bash
sips -c 130 820 --cropOffset 150 150 /tmp/check.png --out /tmp/crop.png
sips -Z 2400 /tmp/crop.png --out /tmp/crop_big.png
```

Expected: no label is clipped in any menu, in any focus state.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/NavigableMenu.kt
git commit
```

Message body:

```
fix(tv): stop focused menu rows from scaling their label off-screen

tv-material3 defaults focusedScale to 1.1f. That is right for a
free-standing card but wrong for a full-width popup row: scale is a
draw-time transform about the centre, so a focused row grows ~85px past
each edge of its menu and drags the left-aligned label out past the
dialog's clip bounds. Confirmed live — a focused "Thriller (4119)"
rendered as "ller (4119)" and a focused "All" disappeared completely.
Fixes the same defect in all five browse filter menus and both player
menus, since they share MenuRow. The Brass focused container is signal
enough on its own.
```

---

## Task 2: Let an open player menu own the D-pad

Fixes bug 1's navigation symptom ("I can go down only, when up dpad is pressed everything collapses").

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt`

**Interfaces:**
- Consumes: `MenuRow` from Task 1 (unchanged signature).
- Produces:
  - `enum class PlayerMenu { Subtitles, Speed }` in package `com.ott.tv.ui.player.components`.
  - `PlayerOverlay` loses its two private `subtitleMenuOpen`/`speedMenuOpen` states and gains two parameters: `openMenu: PlayerMenu?` and `onMenuChange: (PlayerMenu?) -> Unit`.
  - Task 3 relies on `PlayerScreen` owning `var openMenu by remember { mutableStateOf<PlayerMenu?>(null) }` and on the key handler's early-return shape established here.

**Leave the existing next-episode prompt exactly as it is in this task.** Task 3 replaces it. Keeping it here means this commit still ships a working prompt.

- [ ] **Step 1: Add the `PlayerMenu` enum to `PlayerOverlay.kt`**

Insert directly above the `PlayerOverlay` composable (after the `PLAYBACK_SPEEDS` list):

```kotlin
/** Which popup the overlay is showing, if any.
 *
 *  Deliberately hoisted to PlayerScreen rather than kept private here: onPreviewKeyEvent tunnels
 *  root-to-leaf, so PlayerScreen's root Box sees every D-pad press before the menu does. Without
 *  knowing a menu is up, that root handler swallowed Up for its own "hide the controls" shortcut
 *  — which both stole the key the menu needed and faded the menu out along with the controls. */
enum class PlayerMenu { Subtitles, Speed }
```

- [ ] **Step 2: Replace `PlayerOverlay`'s private menu state with parameters**

Delete these two lines from the top of `PlayerOverlay`'s body:

```kotlin
    var subtitleMenuOpen by remember { mutableStateOf(false) }
    var speedMenuOpen by remember { mutableStateOf(false) }
```

Add two parameters to the signature. Put `openMenu` after `playbackSpeed`, and `onMenuChange` directly before `onPlayPause`, so the value/callback grouping of the existing signature is preserved:

```kotlin
@Composable
fun PlayerOverlay(
    session: PlaybackSession,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    showNextEpisode: Boolean,
    subtitleTracks: List<PlaybackTrack>,
    selectedSubtitleIndex: Int?,
    playbackSpeed: Float,
    openMenu: PlayerMenu?,
    playPauseFocusRequester: FocusRequester,
    onMenuChange: (PlayerMenu?) -> Unit,
    onPlayPause: () -> Unit,
    onSkipBack: () -> Unit,
    onSkipForward: () -> Unit,
    onSelectSubtitle: (Int?) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onPlayNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
) {
```

Do **not** remove the `getValue` / `mutableStateOf` / `remember` / `setValue` imports — `focusedButtonIndex` still uses all four.

- [ ] **Step 3: Point the two icon buttons and the two menu blocks at the new parameters**

The subtitles button's `onClick`:

```kotlin
                        onClick = { onMenuChange(PlayerMenu.Subtitles) },
```

The speed button's `onClick`:

```kotlin
                    onClick = { onMenuChange(PlayerMenu.Speed) },
```

And both menu blocks:

```kotlin
        if (openMenu == PlayerMenu.Subtitles) {
            SubtitleMenu(
                tracks = subtitleTracks,
                selectedIndex = selectedSubtitleIndex,
                onSelect = { index ->
                    onSelectSubtitle(index)
                    onMenuChange(null)
                },
                onDismiss = { onMenuChange(null) },
            )
        }

        if (openMenu == PlayerMenu.Speed) {
            SpeedMenu(
                selectedSpeed = playbackSpeed,
                onSelect = { speed ->
                    onSelectSpeed(speed)
                    onMenuChange(null)
                },
                onDismiss = { onMenuChange(null) },
            )
        }
```

- [ ] **Step 4: Hold the state in `PlayerScreen` and pin the controls while a menu is open**

In `PlayerScreen.kt`, add the import:

```kotlin
import com.ott.tv.ui.player.components.PlayerMenu
```

Declare the state next to the other player-chrome state, directly after the `selectedSubtitleIndex` `LaunchedEffect` block and before `val playPauseFocusRequester`:

```kotlin
    var openMenu by remember { mutableStateOf<PlayerMenu?>(null) }
```

Then change the auto-hide effect to key on it and bail out while a menu is up:

```kotlin
    // Controls auto-hide after 4s of inactivity, reappearing on any key press. While hidden,
    // the press that reveals them is consumed for that alone — it does not also seek or
    // toggle play/pause, matching the standard TV-player convention (Netflix, YouTube TV).
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableStateOf(0) }
    LaunchedEffect(interactionTick, openMenu) {
        controlsVisible = true
        // Pinned open while a menu is up: the menus render inside the overlay, so letting the
        // timer run would fade out the very list the viewer is reading. Closing the menu
        // re-runs this effect, which restarts the 4s countdown from that moment.
        if (openMenu != null) return@LaunchedEffect
        delay(4_000)
        controlsVisible = false
    }
```

- [ ] **Step 5: Stand the root key handler down while a menu is open**

In the root `Box`'s `onPreviewKeyEvent`, add the menu check as the **first** thing after the `KeyDown` filter — ahead of the `Key.Back` check, so that Back reaches the menu's own `dismissOnBack` and closes it instead of exiting the player:

```kotlin
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // An open menu owns every key: Up/Down for its own row navigation, Back for its
                // own dismissOnBack. This Box is an ancestor of the menu and onPreviewKeyEvent
                // tunnels root-to-leaf, so without this the Up branch below would eat Up before
                // the menu ever saw it — and blank the menu along with the controls, which is
                // exactly what "only Down works, Up collapses everything" was.
                if (openMenu != null) return@onPreviewKeyEvent false
                // Never swallow Back, even while "revealing" — it must always reach the
                // NavHost so it can pop back to the previous screen. Found live: with this
                // check missing, a Back press while controls were hidden only revealed them
                // instead of exiting the player.
                if (event.key == Key.Back) return@onPreviewKeyEvent false
                if (!controlsVisible) {
                    interactionTick++
                    return@onPreviewKeyEvent true
                }
                // Up dismisses the controls on demand. Deliberately does not bump
                // interactionTick: that would re-trigger the auto-hide effect, which starts by
                // setting controlsVisible = true and would undo this immediately.
                if (event.key == Key.DirectionUp) {
                    controlsVisible = false
                    return@onPreviewKeyEvent true
                }
                interactionTick++
                false
            },
```

- [ ] **Step 6: Pass the state into `PlayerOverlay`**

At the `PlayerOverlay(...)` call site, add the two arguments in signature order — `openMenu` after `playbackSpeed`, `onMenuChange` after `playPauseFocusRequester`:

```kotlin
                    playbackSpeed = playbackSpeed,
                    openMenu = openMenu,
                    playPauseFocusRequester = playPauseFocusRequester,
                    onMenuChange = { openMenu = it },
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
```

- [ ] **Step 7: Compile and run the unit suite**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain
```
Expected: `BUILD SUCCESSFUL` for both.

- [ ] **Step 8: Verify on the device**

Build, install, relaunch and wake exactly as in Task 1 Step 4, then play any title and open the **Speed** menu (navigate right along the control row to the rightmost button and press OK). Check all four behaviours:

1. **Up navigates.** Press Down twice, then Up twice. The Brass highlight must walk back up the list one row per press. Nothing may fade, and the menu must stay on screen.
2. **Up at the top row is inert.** From the first row, press Up again. The menu must stay exactly as it is — no fade, no dismissal, no movement behind it.
3. **The menu survives idling.** Open the menu and leave it untouched for ~10 seconds. It must still be fully visible (this is the auto-hide fix).
4. **Back still closes just the menu.** Press Back once — the menu closes and the player is still playing. Press Back again — now the player exits to the previous screen.

Then repeat 1–4 on the **Subtitles** menu, on a title that actually has subtitle tracks (the subtitles button only renders when `subtitleTracks` is non-empty — "Minions & Monsters" has none, so pick a title that shows five buttons in the control row rather than four).

Finally confirm the plain Up-to-hide shortcut still works when **no** menu is open: with controls visible, press Up once — the controls must fade out.

- [ ] **Step 9: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt
git commit
```

Message body:

```
fix(tv): let an open player menu own the D-pad

onPreviewKeyEvent tunnels root-to-leaf, so PlayerScreen's root Box saw
every press before the subtitle/speed menus did and swallowed Up for its
own hide-the-controls shortcut. Because both menus render inside the
overlay that shortcut fades, that also blanked the menu itself — the
reported "I can go down only, and Up collapses everything". The 4s
auto-hide had the same effect on anyone who paused to read the list.

Menu state moves up to PlayerScreen so the root handler can stand down
while a menu is open, and the auto-hide timer is pinned for as long as
one is up.
```

---

## Task 3: Netflix-style next-episode prompt

Fixes bug 2. Re-read the **Design decision** note in Findings C before starting: the 2-second fill is an entrance animation, not an auto-advance countdown.

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/NextEpisodePrompt.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt` (delete the old prompt block and its two now-unused parameters)
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt` (render the new prompt outside the fade layer, route OK to it, and drop the `STATE_ENDED` auto-advance)

**Interfaces:**
- Consumes: `PlayerMenu`, `openMenu`, and the key-handler shape from Task 2.
- Produces:
  ```kotlin
  @Composable
  fun NextEpisodePrompt(
      onPlay: () -> Unit,
      onFocusChanged: (Boolean) -> Unit,
      modifier: Modifier = Modifier,
  )
  ```
  `PlayerOverlay` loses its `showNextEpisode: Boolean` and `onPlayNextEpisode: () -> Unit` parameters.

- [ ] **Step 1: Create `NextEpisodePrompt.kt`**

```kotlin
package com.ott.tv.ui.player.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night2

/** Long enough to read as a deliberate sweep rather than a flicker, short enough that it is
 *  finished before anyone reaches for the remote. */
private const val FILL_DURATION_MS = 2_000

/**
 * The "Up next" button shown over the last stretch of an episode.
 *
 * Rendered by PlayerScreen rather than by PlayerOverlay, and deliberately so: the overlay is the
 * layer that fades out after 4s of inactivity, and this prompt has to stay on screen while the
 * viewer is watching fullscreen with the controls hidden — that is the whole point of it. It also
 * takes focus on arrival, so OK plays the next episode without the viewer hunting for it.
 *
 * The fill is an entrance animation, not a countdown: PlayerScreen already auto-advances on
 * STATE_ENDED, so nothing here should cut the credits short.
 */
@Composable
fun NextEpisodePrompt(
    onPlay: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    // Verified against onFocusChanged and retried per frame, not trusted to a single call:
    // requestFocus() reports success without focus actually landing (see NavigableMenu, which
    // hit exactly this and is the reference for the pattern).
    LaunchedEffect(Unit) {
        repeat(60) {
            if (focused) return@LaunchedEffect
            runCatching { focusRequester.requestFocus() }
            withFrameNanos { }
        }
    }

    val fill = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fill.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = FILL_DURATION_MS, easing = LinearEasing),
        )
    }

    Surface(
        onClick = onPlay,
        // Container stays Night2 in every state so the sweep below is the only thing that
        // changes; focus is carried by the border instead. Explicit colors because a
        // tv-material3 Surface overpaints whatever a Modifier.background() drew.
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Night2,
            contentColor = Bone,
            focusedContainerColor = Night2,
            focusedContentColor = Bone,
            pressedContainerColor = Night2,
            pressedContentColor = Bone,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, BrassHot),
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        modifier = modifier
            .focusRequester(focusRequester)
            // hasFocus, not isFocused: this modifier sits outside the Surface's own focusable,
            // which reports isFocused=false / hasFocus=true when the Surface holds focus.
            .onFocusChanged {
                focused = it.hasFocus
                onFocusChanged(it.hasFocus)
            }
            .clip(RoundedCornerShape(8.dp)),
    ) {
        Column(
            modifier = Modifier
                // Drawn after the Surface's own container and before the text, so the sweep
                // passes between them and leaves both labels legible the whole way across.
                .drawBehind {
                    drawRect(
                        color = Brass.copy(alpha = 0.35f),
                        size = Size(width = size.width * fill.value, height = size.height),
                    )
                }
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = "Up next", color = Ash, fontSize = 12.sp)
            Text(
                text = "Play next episode",
                color = Bone,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
```

- [ ] **Step 2: Remove the old prompt from `PlayerOverlay`**

Delete this whole block from the end of `PlayerOverlay`'s root `Box`:

```kotlin
        if (showNextEpisode) {
            Surface(
                onClick = onPlayNextEpisode,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Night2),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = "Up next", color = Ash, fontSize = 12.sp)
                    Text(text = "Play next episode", color = Bone, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
```

Then delete the two parameters it used — `showNextEpisode: Boolean,` and `onPlayNextEpisode: () -> Unit,` — from `PlayerOverlay`'s signature, and delete these two now-unused imports:

```kotlin
import androidx.tv.material3.Surface
import com.ott.tv.ui.theme.Night2
```

Keep every other import: `Alignment`, `Arrangement`, `Column`, `padding`, `clip`, `RoundedCornerShape`, `background`, `Ash` and `Bone` are all still used by the title block, the timestamp row, or `ProgressBar`.

- [ ] **Step 3: Render the prompt from `PlayerScreen`, outside the fade layer**

In `PlayerScreen.kt` add the import:

```kotlin
import com.ott.tv.ui.player.components.NextEpisodePrompt
```

Add the focus-tracking state next to `openMenu` (added in Task 2):

```kotlin
    var nextEpisodeFocused by remember { mutableStateOf(false) }
```

Then replace the whole `is PlayerUiState.Loaded -> { ... }` branch body with the following. Note that `showNextEpisode` is lifted into a local so the prompt, the overlay and the effect all read the same value, and that `PlayerOverlay` no longer receives `showNextEpisode`/`onPlayNextEpisode`:

```kotlin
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
                    playPauseFocusRequester = playPauseFocusRequester,
                    onMenuChange = { openMenu = it },
                    onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                    onSkipBack = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                    onSkipForward = { player.seekTo(player.currentPosition + 10_000) },
                    onSelectSubtitle = { selectedSubtitleIndex = it },
                    onSelectSpeed = { speed ->
                        player.setPlaybackSpeed(speed)
                        playbackSpeed = speed
                    },
                    modifier = Modifier.alpha(if (controlsVisible) 1f else 0f),
                )

                // Sibling of the overlay rather than a child of it, and so deliberately outside
                // that alpha: the prompt has to stay on screen once the controls fade, which is
                // the state the viewer is actually in while watching.
                if (showNextEpisode) {
                    NextEpisodePrompt(
                        onPlay = { current.session.nextEpisodeId?.let { onWatch("episode", it) } },
                        onFocusChanged = { nextEpisodeFocused = it },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(48.dp),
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
```

- [ ] **Step 4: Let OK reach the prompt while the controls are hidden**

The prompt outlives the controls, so an OK press aimed at it would otherwise be eaten by the "reveal the controls" branch. In the root `Box`'s `onPreviewKeyEvent`, add this **immediately before** the `if (!controlsVisible)` branch:

```kotlin
                // The prompt stays visible after the controls fade, so an OK press aimed at it
                // has to reach it rather than being spent revealing chrome the viewer did not
                // ask for. Scoped to OK only: arrow keys still reveal the controls first, so
                // navigating away from the prompt never lands focus on an invisible button.
                if (nextEpisodeFocused &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    return@onPreviewKeyEvent false
                }
```

The handler's final order is therefore: `KeyDown` filter → `openMenu` → `Back` → prompt OK → reveal-if-hidden → Up-to-hide → default.

- [ ] **Step 5: Remove the end-of-episode auto-advance**

The prompt is now the only way to the next episode, so the player must stop advancing on its own. In `PlayerScreen.kt`, replace the whole error/natural-end listener block with an error-only listener:

```kotlin
    // Player error listener, added once for the player's lifetime.
    //
    // It used to also advance to the next episode on STATE_ENDED. That is deliberately gone:
    // the content does not carry reliable end timing, so the player must never move on by
    // itself — the viewer always chooses, via the next-episode prompt, which stays on screen
    // once an episode reaches its end.
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                viewModel.onPlayerError(error.message ?: "Playback error")
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
```

That deletes the `val currentOnWatch = rememberUpdatedState(onWatch)` line above it, which was only there to keep the listener's `onWatch` reference fresh. Also delete its now-unused import:

```kotlin
import androidx.compose.runtime.rememberUpdatedState
```

Keep the `onWatch` parameter itself — `NextEpisodePrompt`'s `onPlay` still calls it. Keep the `Player` and `PlaybackException` imports; the error listener still uses both.

- [ ] **Step 6: Compile and run the unit suite**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain
```
Expected: `BUILD SUCCESSFUL` for both. If the compiler reports an unused-parameter or unresolved-reference error in `PlayerOverlay.kt`, a call-site argument was missed in Step 2 — fix it there rather than re-adding the parameter.

- [ ] **Step 7: Verify on the device**

The prompt only appears in the **final 60 seconds of an episode that has a next episode**, so movies cannot be used to test it. Pick a series, open an episode that is not the last of its season, and seek to near the end. Fastest route: start playback, then hold the skip-forward button (rightmost-but-one in the control row) until the elapsed time is within a minute of the total shown at the right of the progress bar.

Verify:

1. **It arrives with a sweep.** As it appears, a Brass fill sweeps left→right across the card over about two seconds. Take two screenshots roughly a second apart to catch it mid-fill and confirm the fill is partial in the first and complete in the second.
2. **It survives the controls hiding.** Wait ~5 seconds without touching the remote. The transport controls, progress bar and title must fade; the "Up next" card must remain fully visible in the bottom right, with its BrassHot focus border.
3. **OK plays the next episode while the controls are hidden.** From that state press OK once. The next episode must start (title at the top left changes). This is the Step 4 fix — if instead the controls merely reappear, `nextEpisodeFocused` is not being set, which almost certainly means `onFocusChanged` is reading `isFocused` instead of `hasFocus`.
4. **It does not hijack the whole remote.** Re-run to the prompt, and this time press Left. The controls must come back up and focus must move into the control row; the card stays visible.
5. **Both labels stay readable throughout the fill.** Screenshot mid-sweep and confirm "Up next" and "Play next episode" are legible over the Brass wash.
6. **The player never advances by itself.** Let the episode run all the way to its end without touching the remote, then wait ~10 seconds. It must stop there with the prompt still on screen — it must **not** load the next episode. Then press OK and confirm the next episode starts. This is the Step 5 change; if it jumps on its own, the `STATE_ENDED` branch was not fully removed.

- [ ] **Step 8: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/NextEpisodePrompt.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt
git commit
```

Message body:

```
feat(tv): give the next-episode prompt an entrance and a life of its own

It used to sit inside the overlay's fade layer, which meant it was
invisible in exactly the state it is meant for — fullscreen playback
with the controls hidden — and it arrived with no treatment at all, so
there was nothing to notice. It is now a sibling of the overlay rather
than a child, sweeps a Brass fill left to right over two seconds as it
arrives, takes focus so OK plays the next episode without hunting for
it, and stays put once the controls fade.

The sweep is an entrance animation, not a countdown, and the player no
longer advances on STATE_ENDED either: the content does not carry
reliable end timing, so moving to the next episode is now always the
viewer's own choice.
```

---

## Task 4: Whole-player regression pass

The previous round proved that focus defects in this app hide behind each other, so re-walk everything the three fixes touched, plus the screens next to them.

**Files:** none — verification only.

**Interfaces:**
- Consumes: everything from Tasks 1–3.
- Produces: nothing.

- [ ] **Step 1: Install a clean build and start an error log**

```bash
cd apps/tv && export JAVA_HOME=/opt/homebrew/opt/openjdk@17 && ./gradlew :app:assembleDebug --console=plain
ADB=/Users/rahil/Library/Android/sdk/platform-tools/adb
$ADB connect 192.168.10.180:5555
$ADB -s 192.168.10.180:5555 install -r app/build/outputs/apk/debug/app-debug.apk
$ADB -s 192.168.10.180:5555 logcat -c
$ADB -s 192.168.10.180:5555 shell input keyevent KEYCODE_WAKEUP
$ADB -s 192.168.10.180:5555 shell am force-stop com.ott.tv
$ADB -s 192.168.10.180:5555 shell am start -n com.ott.tv/.MainActivity
```

- [ ] **Step 2: Walk every affected surface**

Give each screen ~7s to load, and screenshot at each checkpoint.

- **Browse (Movies, then Series):** open Genre, Language and Sort in turn. In each — labels complete in every row and every state; Up and Down both walk the highlight; Up at the top row is inert; picking a row applies the filter and returns focus to the chip that opened it.
- **Browse grid:** hold Down through ~10 rows. Focus keeps moving, new pages keep loading, focus never sticks.
- **Nav rail:** open it from Home, Movies and Series. Each time it must focus the destination you are currently on.
- **Title detail:** open a series. Season chips still show Brass when selected and are still readable.
- **Player, no menu:** Up hides the controls; any key brings them back; the reveal press does nothing else.
- **Player, menus:** Speed and Subtitles both navigate up and down, survive 10s idle, and close on Back without exiting the player.
- **Player, next episode:** as Task 3 Step 7, including check 6 — an episode that runs to its end must stop and wait rather than loading the next one by itself.

- [ ] **Step 3: Confirm the log is clean**

```bash
$ADB -s 192.168.10.180:5555 logcat -d -v time \
  | grep -i "FATAL EXCEPTION\|FocusRequester is not initialized\|AndroidRuntime"
```

Expected: no output. Anything here is a real defect — fix it, rebuild, and re-walk the affected surface before continuing.

- [ ] **Step 4: Report**

Summarise for the user: which of the three reported bugs are confirmed fixed on the device, with the screenshot evidence for each, and anything found along the way that was left alone.

---

## Self-Review

**Spec coverage.** Bug 1 is covered twice — its text symptom by Task 1 and its navigation symptom by Task 2. Bug 2 is covered by Task 3. Bug 3 is covered by Task 1, which fixes `MenuRow` for all 8 call sites including the five browse filter menus. Task 4 gates the lot.

**Placeholders.** None. Every code step carries the code to write, every verification step carries the command to run and the result to expect.

**Type consistency.** `PlayerMenu` is defined in Task 2 and consumed by name in Tasks 2 and 3. `NextEpisodePrompt(onPlay, onFocusChanged, modifier)` is declared in Task 3's Interfaces block and matches its definition and its call site. `openMenu`/`onMenuChange` appear in `PlayerOverlay`'s signature, at its call site, and in the key handler with the same names and types. `nextEpisodeFocused` is declared in Task 3 Step 3 and read in Task 3 Step 4. Task 3 removes `showNextEpisode`/`onPlayNextEpisode` from `PlayerOverlay` and correspondingly drops them from the call site it rewrites in full.

**Behaviour change beyond the three bugs.** Task 3 Step 5 removes the end-of-episode auto-advance. This is deliberate and was confirmed with the user, but it is the one change here that alters something which was previously working as designed, so call it out when reporting the round as done.

**Known risk to watch.** Task 3 makes the prompt take focus during the last 60 seconds of an episode. That is intentional and matches Netflix, but it does mean an OK press in that window plays the next episode rather than toggling pause. The prompt is visibly focused when that is true, so it should read correctly — but if it feels wrong on the device, the fix is to drop the auto-focus `LaunchedEffect` from `NextEpisodePrompt` and reach the button with the D-pad instead. Do **not** "fix" it by restoring any form of automatic advance.

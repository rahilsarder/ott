# TV speed label and Search scroll — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The player's speed button shows the current speed (`1x`, `2x`, …) instead of an icon, and every new Search result list opens at its first row.

**Architecture:** A pure `speedLabel(Float)` function, unit tested, feeds a `Text` inside the existing speed `IconButton`. `TitleGrid` takes an optional `LazyGridState`. `SearchScreen` owns that state and scrolls it to item 0 whenever the result titles change, unless the grid has focus.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2024.06.00, foundation 1.6), androidx.tv material3 1.0.0, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-12-17-tv-speed-label-search-scroll-design.md`

## Global Constraints

- Work on `main`. Stage files by explicit path only. Never commit `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/NetworkConfig.kt`, `.claude/launch.json`, `apps/tv/app/src/debug/`, or `docs/superpowers/plans/2026-09-15-tv-browse.md`.
- Do not touch `ops/`, do not push, and do not deploy.
- Gradle, run from `apps/tv`, with `JAVA_HOME=/opt/homebrew/opt/openjdk@21 ANDROID_HOME=/Users/rahil/Library/Android/sdk`:
  - Unit tests: `./gradlew :app:testDebugUnitTest`.
  - Debug APK: `./gradlew :app:assembleDebug`.
- Device: Mi Box at `192.168.10.180:5555`. adb is `/Users/rahil/Library/Android/sdk/platform-tools/adb`. If you see "No route to host" while ping works, run `adb kill-server && adb start-server` and reconnect.
- Speed labels are exactly `1x`, `1.25x`, `1.5x`, `1.75x`, `2x`. Any other speed is formatted with `Locale.ROOT` and trailing zeros dropped.
- Speed text style: 13 sp, `FontWeight.SemiBold`, no explicit colour (it inherits the button's content colour). The content description is `Playback speed, <label>`.
- Commit trailer: `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **A search response arrives after the viewer has moved into the grid.** Expected: their focus and position stay put, with no jump to the top and no lost focus. Device check in Task 2.
2. **A comma-decimal locale.** Expected: the speed shows `1.25x`, never `1,25x`. Covered by the `speedLabel` test run under a German default locale in Task 1.
3. **Speed text on a focused button.** Expected: the text stays readable against the near-white focused button, because it inherits the content colour. Device check in Task 1.
4. **Search goes from "No results" back to a grid** (for example "mx" then "m"). Expected: the grid opens at the top. Device check in Task 2.
5. **Watchlist.** Expected: unchanged. It still opens with its first card focused and scrolls row by row. Device check in Task 3.

---

### Task 1: Speed button shows the current speed

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/SpeedLabel.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt`. Move `PLAYBACK_SPEEDS` out of this file, and change the speed `IconButton` at about lines 224-231.
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/player/SpeedLabelTest.kt`

**Interfaces:**
- Produces: `internal val PLAYBACK_SPEEDS: List<Pair<String, Float>>`, with the same five entries moved verbatim from `PlayerOverlay.kt`, and `internal fun speedLabel(speed: Float): String`. Both live in package `com.ott.tv.ui.player`. `SpeedMenu` keeps using `PLAYBACK_SPEEDS` via an import.

- [ ] **Step 1: Write the failing test** `SpeedLabelTest`, with these cases:

```kotlin
@Test fun `listed speeds use their menu label`() {
    assertEquals(listOf("1x", "1.25x", "1.5x", "1.75x", "2x"),
        listOf(1f, 1.25f, 1.5f, 1.75f, 2f).map(::speedLabel))
}
@Test fun `unlisted speeds drop trailing zeros`() {
    assertEquals("0.5x", speedLabel(0.5f))
    assertEquals("3x", speedLabel(3f))
}
@Test fun `labels never use a comma decimal`() {
    val saved = java.util.Locale.getDefault()
    try {
        java.util.Locale.setDefault(java.util.Locale.GERMANY)
        assertEquals("1.25x", speedLabel(1.25f))
        assertEquals("0.75x", speedLabel(0.75f))
    } finally { java.util.Locale.setDefault(saved) }
}
```

- [ ] **Step 2: Run it.**
  - Run: `./gradlew :app:testDebugUnitTest --tests '*SpeedLabelTest*'`
  - Expected: compilation FAILS, with `speedLabel` and `PLAYBACK_SPEEDS` unresolved.

- [ ] **Step 3: Implement.**
  - Move `PLAYBACK_SPEEDS` into `SpeedLabel.kt` as `internal`, keeping its KDoc.
  - Write `speedLabel`. A speed found in the list returns that entry's label. Any other speed goes through `BigDecimal(speed.toString()).stripTrailingZeros().toPlainString() + "x"`, which does not depend on locale.
  - In `PlayerOverlay.kt`, replace the speed button's `Icon(Icons.Filled.Speed …)` with `Text(text = label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)`, where `label = speedLabel(playbackSpeed)`.
  - Add `Modifier.semantics { contentDescription = "Playback speed, $label" }` on the button.
  - Remove the now-unused `Icons.filled.Speed` import.

- [ ] **Step 4: Run the tests.**
  - Run: `./gradlew :app:testDebugUnitTest`
  - Expected: PASS. The whole suite is green: 96 earlier tests plus 3 new ones.

- [ ] **Step 5: Check on the device.**
  - Build, install, and play John Doe.
  - Reveal the controls. The speed button reads `1x`.
  - Move focus to it. The text stays readable on the focused button.
  - OK opens the menu. Pick `1.5x`. The button reads `1.5x`.
  - Repeat with `2x`, then set it back to `1x`.
  - Take a cropped screenshot of the control row for each step.

- [ ] **Step 6: Commit** `SpeedLabel.kt`, `SpeedLabelTest.kt` and `PlayerOverlay.kt` with the message `feat(tv): show the current playback speed on the player's speed button`.

### Task 2: Search results open at the top

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/SearchScreen.kt`

**Interfaces:**
- Produces: `TitleGrid(..., state: LazyGridState = rememberLazyGridState())`, passed to `LazyVerticalGrid(state = state)`. Watchlist's call does not change.

This is a Compose scroll-state behaviour. The project has no instrumented UI test setup (there is no `androidTest`), so the Mi Box is the test. Do the "before" capture first. It is the failing test.

- [ ] **Step 1: Capture the bug on the current build (RED).**
  - Launch the app. Press Down once, then Left three times, to reach the nav rail. Press Down five times to reach Search, then OK. Focus lands on A.
  - Type M O N E Y. From A, the key moves are:
    - Down, Down, OK (M)
    - Right, Right, OK (O)
    - Left, OK (N)
    - Up, Up, Right ×3, OK (E)
    - Down ×4, Left ×4, OK (Y)
  - Wait about 0.5 s between keys and about 2 s after Y.
  - Screenshot. Expected (the bug): the first visible row is not Money / Moneyball / Money Plane, and a card is cut off at the top.

- [ ] **Step 2: Implement.**
  - In `TitleGrid`, add the `state` parameter and pass it to the grid.
  - In `SearchScreen`:
    - Create `val gridState = rememberLazyGridState()` and `var gridHasFocus by remember { mutableStateOf(false) }`.
    - Put `Modifier.onFocusChanged { gridHasFocus = it.hasFocus }` on the results `Box`.
    - Take `val titles = (state as? SearchUiState.Results)?.titles`.
    - Add `LaunchedEffect(titles) { if (!gridHasFocus) gridState.scrollToItem(0) }`.
    - Pass `state = gridState` to `TitleGrid`.
  - Update the "Safe to swap freely" comment, so it says why the reset is skipped while the grid has focus.

- [ ] **Step 3: Run the tests.**
  - Run: `./gradlew :app:testDebugUnitTest`
  - Expected: PASS, with the suite unchanged and green.

- [ ] **Step 4: Check on the device (GREEN).** Build and install, then repeat Step 1.
  - Expected: the first row is Money, Moneyball, Money Plane, fully visible. Screenshot it.
  - Then press DEL twice, which gives "MON". Expected: the first row is Monsoon, Money, Monica.
  - Then type X ("MONX"). Expected: "No results" or a short list.
  - Then press DEL. Expected: the grid opens at the top again.

- [ ] **Step 5: Check Review Focus #1 on the device.**
  - Type "MONE", then immediately press Right until focus enters the grid, before the response lands. adb key gaps of about 0.3 s are fast enough.
  - Move focus down one row.
  - Expected: when the response arrives, focus stays on a card and nothing jumps to the top while focus is in the grid.
  - If you can't win that race over adb, ledger a Ruling saying so.

- [ ] **Step 6: Commit** `TitleGrid.kt` and `SearchScreen.kt` with the message `fix(tv): open each new set of Search results at the top`.

### Task 3: Regression pass and handoff

- [ ] **Step 1: Run the full suite.**
  - Run: `./gradlew :app:testDebugUnitTest`
  - Expected: 99 tests, 0 failures.
- [ ] **Step 2: Check Watchlist on the device.** It opens with its first card focused, and Down scrolls row by row.
- [ ] **Step 3: Check the player on the device.** Scrubbing still works: Right reveals the controls with the timeline focused. Down then Right ×3 reaches the speed button.
- [ ] **Step 4: Leave the final debug build installed.** `git status --porcelain` lists only the four local-only paths.
- [ ] **Step 5: Run the final review.**
  - Do the whole-branch review on the most capable model, with this plan's Review Focus verbatim. The merge base is the commit before Task 1.
  - Fix any Critical or Important findings in one pass.
  - Ledger the Minors.

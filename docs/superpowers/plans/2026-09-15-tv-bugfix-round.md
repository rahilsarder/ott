# Android TV — Bug-Fix Round (Browse, Player, Focus & Highlight Colors)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix eight reported defects across the Browse (Movies/Series), Player, Title Detail, and nav-rail screens of `apps/tv`.

**Architecture:** No new screens or endpoints. Every fix is a correction to existing Compose UI code, plus one small `BrowseViewModel` state change. Two shared root causes (Themes A and B below) explain six of the eight defects — read that section before starting any task.

**Tech Stack:** Kotlin, Jetpack Compose, `androidx.tv:tv-material3` 1.0.0, Media3/ExoPlayer 1.4.1, Hilt.

---

## Environment (needed for every task)

```bash
export JAVA_HOME="/opt/homebrew/opt/openjdk@17"
export ADB="/Users/rahil/Library/Android/sdk/platform-tools/adb"
cd apps/tv
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:assembleDebug -q       # build
$ADB -s 192.168.10.180:5555 install -r app/build/outputs/apk/debug/app-debug.apk
$ADB -s 192.168.10.180:5555 shell am force-stop com.ott.tv
$ADB -s 192.168.10.180:5555 shell monkey -p com.ott.tv -c android.intent.category.LAUNCHER 1
```

- The app now points at the **live** backend (`http://revera.ihub.live/api/`, see `data/api/NetworkConfig.kt`). No local API/DB is needed.
- Cold start on this device takes **8–12 seconds**. Wait before sending the first keypress or you will mis-read the result.
- `adb shell input keyevent` is occasionally dropped on this hardware. Space presses ~1s apart, and confirm with a screenshot rather than assuming a press landed.
- `adb shell screencap` **cannot capture ExoPlayer's video surface** (it renders as black). That is a screenshot artifact, not a bug. Compose overlays on top of it do capture correctly.

## Global Constraints

- Do not introduce new dependencies. Everything needed is already on the classpath.
- Keep the existing `Loading` / `Loaded` / `Error` sealed-interface pattern in ViewModels.
- Keep the project's existing palette (`ui/theme/Color.kt`): `Night`, `Night2`, `Night3`, `Brass`, `BrassHot`, `Bone`, `Ash`, `AshDim`.
- Run `./gradlew :app:testDebugUnitTest` after every task; it must stay green.
- Commit after each task. End every commit message with the `Co-Authored-By:` trailer your environment specifies.
- Verify on the physical device before declaring a task done. Every defect in this document reached production precisely because it was reasoned about but not exercised.

---

## Read first: the two root causes behind most of these bugs

### Theme A — `FocusRequester` only works on **currently composed** nodes

`FocusRequester.requestFocus()` throws `IllegalStateException` ("FocusRequester is not initialized") if the node carrying `Modifier.focusRequester(...)` is not composed at that moment. **Lazy containers (`LazyColumn`, `LazyRow`, `LazyVerticalGrid`) only compose a window of items** — anything scrolled past, or below the viewport, is disposed or never created.

This is confirmed on-device, not theorised. Pressing Down through the Movies grid produces, in `adb logcat`:

```
I System.out: FocusRequester is not initialized. Here are some possible fixes:
I System.out: 1. Remember the FocusRequester: val focusRequester = remember { FocusRequester() }
I System.out: 2. Did you forget to add a Modifier.focusRequester() ?
```

Consequences, all observed:
- Grid navigation dead-ends after ~3 rows (Bug 1).
- Up out of the grid also dead-ends, because rows scrolled off the **top** are disposed too — which is why pressing Up four times then Center opened a poster instead of the filter bar.
- Filter menus sometimes never receive focus at all, so D-pad presses drive the screen *behind* the menu (Bug 2's "only background is moving").

**Rule going forward:** manual index-tracked focus driving (`requestFocus()` on a list of requesters) is only valid when **every** participant is guaranteed composed — i.e. a plain `Row`/`Column`, never a lazy container. In lazy containers, rely on Compose's built-in directional focus search, which handles scrolling and composition for you.

The earlier evidence that "default focus search is unreliable in this app" came from a `Row` of `tv-material3` `IconButton`s and a `LazyColumn` of `Surface`s. It was over-generalised into "never trust default search anywhere", and that generalisation is what broke the grid. Default search is the correct tool for `LazyVerticalGrid`.

### Theme B — `tv-material3` components paint their **own** container color per state

`androidx.tv.material3.Surface(onClick = …)` and `NavigationDrawerItem` draw a container color chosen by their `colors` parameter for the current interaction state. A `Modifier.background(...)` under them is **overpainted** and has no effect in that state.

Verified signatures (decompiled from `tv-material-1.0.0.aar`):

```kotlin
ClickableSurfaceDefaults.colors(
    containerColor, contentColor,
    focusedContainerColor, focusedContentColor,
    pressedContainerColor, pressedContentColor,
    disabledContainerColor, disabledContentColor,
): ClickableSurfaceColors

NavigationDrawerItemDefaults.colors(
    containerColor, contentColor, inactiveContentColor,
    focusedContainerColor, focusedContentColor,
    pressedContainerColor, pressedContentColor,
    selectedContainerColor, selectedContentColor,
    disabledContainerColor, disabledContentColor, disabledInactiveContentColor,
    focusedSelectedContainerColor, focusedSelectedContentColor,
    pressedSelectedContainerColor, pressedSelectedContentColor,
): NavigationDrawerItemColors
```

Both default `focusedContainerColor` to the theme's **light** `inverseSurface`. That is the reported "color issue when highlighted": a focused row becomes a near-white bar, and because the code also passes an explicit light `color=` to its `Text`, the label becomes invisible on it.

`PosterCard` is unaffected only by accident — its content is an opaque image that covers the whole surface.

**Rule going forward:** whenever a `Surface(onClick=…)` or `NavigationDrawerItem` needs custom colors, pass an explicit `colors = …Defaults.colors(...)` with **named arguments**, and let the content inherit `contentColor` (omit `color=` on the `Text`) instead of hard-coding it.

---

## Task 1: Browse grid — restore navigation and fix pagination

**Symptom (reported):** "Pagination is not working and contents are not loading towards the end of movies/series."

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/components/BrowseGrid.kt` (full rewrite, below)
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/components/FilterBar.kt` (remove the Down special-case)
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/BrowseScreen.kt` (drop the `upFocusRequester` argument)

**Root cause:** Theme A. `BrowseGrid` drives Left/Right/Up/Down itself via a list of one `FocusRequester` per item, but `LazyVerticalGrid` composes only a window, so `requestFocus()` on an off-window index throws and is swallowed. Focus stalls, so `focusedIndex` stops advancing, so the `LaunchedEffect(focusedIndex, …)` that calls `onNearEnd()` never fires — no page 2, ever. Paging was additionally tied to focus position rather than to what the grid had actually laid out.

- [ ] **Step 1: Rewrite `BrowseGrid.kt`**

```kotlin
package com.ott.tv.ui.browse.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard
import com.ott.tv.ui.nav.NavRailContentInset
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull

/** How many rows from the end to start loading the next page. */
private const val LOAD_MORE_ROW_THRESHOLD = 2

/**
 * Focus is left to Compose's own directional search here. An earlier version drove focus
 * manually with one FocusRequester per item, which cannot work in a lazy container: the grid
 * composes only a window, so requesting focus on an off-window index throws
 * ("FocusRequester is not initialized"), focus stalls a few rows in, and paging — which was
 * keyed off the focused index — stops with it. Built-in search handles scrolling, composition
 * and bring-into-view for exactly this case.
 */
@Composable
fun BrowseGrid(
    items: List<TitleCard>,
    columns: Int,
    onTitleClick: (String) -> Unit,
    onNearEnd: () -> Unit,
    firstItemFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    // Driven off what the grid has actually laid out, never off which item has focus: a stalled
    // focus index silently stops paging forever, whereas layoutInfo always reflects reality.
    LaunchedEffect(gridState, items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { lastVisibleIndex ->
                if (items.isNotEmpty() &&
                    lastVisibleIndex >= items.lastIndex - columns * LOAD_MORE_ROW_THRESHOLD
                ) {
                    onNearEnd()
                }
            }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp, top = 8.dp, bottom = 48.dp),
        modifier = modifier,
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            PosterCard(
                title = item,
                onClick = { onTitleClick(item.slug) },
                // Only item 0 carries a requester, for the screen's initial focus. It is the one
                // index guaranteed composed at first load; deeper indices are not (see Theme A).
                modifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
            )
        }
    }
}
```

- [ ] **Step 2: Remove the Down special-case from `FilterBar.kt`**

Down out of the filter bar must go through the same default search as everything else, so it lands on whichever grid row is actually on screen rather than a possibly-disposed item 0.

In `FilterBar.kt`, delete the `downFocusRequester` parameter and the `Key.DirectionDown` branch, leaving only Left/Right:

```kotlin
        modifier = modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val delta = when (event.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> return@onPreviewKeyEvent false
            }
            val targetIndex = focusedIndex + delta
            requesters.getOrNull(targetIndex)?.let {
                focusedIndex = targetIndex
                it.requestFocus()
                true
            } ?: false
        },
```

The Left/Right driving stays: all three buttons are in a plain `Row` and always composed, so Theme A does not apply, and this row is the same shape as the Player control row where default search genuinely did fail.

- [ ] **Step 3: Update the call sites in `BrowseScreen.kt`**

- Drop `downFocusRequester = firstItemFocusRequester` from the `FilterBar(...)` call.
- Drop `upFocusRequester = genreFocusRequester` from the `BrowseGrid(...)` call.
- Keep `firstItemFocusRequester = firstItemFocusRequester` on `BrowseGrid`.
- Add initial focus so the screen isn't focusless on arrival — put this next to the other `remember`s in `BrowseScreen`:

```kotlin
    val loadedItemCount = (state as? BrowseUiState.Loaded)?.items?.size ?: 0
    LaunchedEffect(loadedItemCount > 0) {
        if (loadedItemCount > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }
```

- [ ] **Step 4: Build, install, verify on device**

Navigate to Movies, then check each of these:
- Down repeatedly walks all the way down the grid; the grid scrolls with it and never dead-ends.
- Passing roughly the second-to-last row triggers a fetch — watch `adb logcat | grep -i "catalog/browse"` or the network tab equivalent; you should see a request carrying a non-empty `cursor`, and more posters should appear.
- Up from the top row reaches the filter bar.
- Left/Right moves across a row and stops at the row edges.
- `adb logcat | grep "FocusRequester is not initialized"` is **empty** for the whole session.

If Left/Right *within* a row misbehaves after this change (it should not — but this app has surprised us before), the narrow fallback is to reinstate manual Left/Right handling **only**, which is safe because both neighbours in a row are always composed together. Do not reinstate manual Up/Down under any circumstances.

- [ ] **Step 5: Run tests and commit**

```bash
./gradlew :app:testDebugUnitTest
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/
git commit   # "fix(tv): make browse grid navigable and paginating"
```

---

## Task 2: Filter menus — make them reliably take focus

**Symptom (reported):** "Genre pickers are a hit/miss, sometimes working & sometimes only background is moving."

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/NavigableMenu.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt` (`SubtitleMenu`, `SpeedMenu` call sites)
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/BrowseScreen.kt` (three menu call sites)

**Root cause:** Theme A again, as a race. `NavigableMenu` opens and immediately runs `LaunchedEffect(Unit) { runCatching { rowRequesters[selectedRowIndex].requestFocus() } }`, but its rows live in a `LazyColumn` and are not always attached in that first frame. The `runCatching` swallows the failure silently, so focus stays on the filter button *behind* the menu. Because `onPreviewKeyEvent` only tunnels through ancestors of the **focused** node, the menu's own key handler is then never consulted and the D-pad drives the grid behind it — exactly "only background is moving". Whether the race is won differs run to run, hence "hit and miss".

**Fix:** make every row non-lazy so all requesters are always attached, and retry the initial focus request across frames until it succeeds.

- [ ] **Step 1: Rewrite `NavigableMenu` (keep `dismissOnBack` and `MenuRow` in the same file)**

Replace the `NavigableMenu` composable with:

```kotlin
/**
 * Shared shell for any popup selection list (subtitle track, playback speed, a browse filter).
 * Dismisses on Back or an outside click and drives its own Up/Down order.
 *
 * The rows are a plain Column, deliberately not a LazyColumn: this menu drives focus with
 * FocusRequesters, and those only work on composed nodes. With a lazy list the initial
 * requestFocus() routinely lost a race against composition, failed silently, and left focus on
 * whatever opened the menu — so D-pad presses moved the screen behind the menu instead of the
 * menu itself. These lists are at most a few dozen rows; composing them all is cheap.
 */
@Composable
fun NavigableMenu(
    rowCount: Int,
    selectedRowIndex: Int,
    onDismiss: () -> Unit,
    content: @Composable (requesterFor: (Int) -> Modifier) -> Unit,
) {
    if (rowCount <= 0) return
    val rowRequesters = remember(rowCount) { List(rowCount) { FocusRequester() } }
    var focusedRowIndex by remember(rowCount) {
        mutableStateOf(selectedRowIndex.coerceIn(0, rowCount - 1))
    }

    // Retried across frames rather than attempted once: the rows compose in the same frame this
    // effect first runs, and a single attempt lost that race often enough to make the menus feel
    // random. Bails out as soon as one attempt sticks.
    LaunchedEffect(rowCount) {
        repeat(10) {
            if (runCatching { rowRequesters[focusedRowIndex].requestFocus() }.isSuccess) {
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }

    Surface(
        onClick = onDismiss,
        modifier = Modifier
            .padding(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Night2)
            .dismissOnBack(onDismiss)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val delta = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onPreviewKeyEvent false
                }
                val targetIndex = focusedRowIndex + delta
                rowRequesters.getOrNull(targetIndex)?.let {
                    focusedRowIndex = targetIndex
                    it.requestFocus()
                    true
                } ?: true // consume at the ends so the screen behind never moves instead
            },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            content { index -> Modifier.focusRequester(rowRequesters[index]) }
        }
    }
}
```

Imports to add: `androidx.compose.foundation.layout.Column`, `androidx.compose.foundation.layout.heightIn`, `androidx.compose.foundation.rememberScrollState`, `androidx.compose.foundation.verticalScroll`, `androidx.compose.runtime.withFrameNanos`. Remove the now-unused `LazyColumn`, `LazyListScope` and `PaddingValues` imports.

Note the end-of-list behaviour changed from `?: false` to `?: true`: at the first/last row the menu now **swallows** the keypress rather than letting it fall through to the screen behind, which is the other half of the "background moves" complaint.

- [ ] **Step 2: Update the five call sites from lazy DSL to plain loops**

The `content` lambda is no longer a `LazyListScope`, so `item { }` / `items(n) { }` must become ordinary composable calls.

`PlayerOverlay.kt` — `SubtitleMenu`:

```kotlin
    NavigableMenu(rowCount = tracks.size + 1, selectedRowIndex = selectedRowIndex, onDismiss = onDismiss) { requesterFor ->
        MenuRow(
            label = "Off",
            selected = selectedIndex == null,
            onClick = { onSelect(null) },
            modifier = requesterFor(0),
        )
        tracks.forEachIndexed { index, track ->
            MenuRow(
                label = track.label,
                selected = selectedIndex == index,
                onClick = { onSelect(index) },
                modifier = requesterFor(index + 1),
            )
        }
    }
```

`PlayerOverlay.kt` — `SpeedMenu`:

```kotlin
    NavigableMenu(rowCount = PLAYBACK_SPEEDS.size, selectedRowIndex = selectedRowIndex, onDismiss = onDismiss) { requesterFor ->
        PLAYBACK_SPEEDS.forEachIndexed { index, (label, speed) ->
            MenuRow(
                label = label,
                selected = selectedSpeed == speed,
                onClick = { onSelect(speed) },
                modifier = requesterFor(index),
            )
        }
    }
```

`BrowseScreen.kt` — apply the same transformation to all three menus. The genre menu becomes:

```kotlin
            NavigableMenu(rowCount = genres.size + 1, selectedRowIndex = selectedIndex, onDismiss = { genreMenuOpen = false }) { requesterFor ->
                MenuRow(
                    label = "All",
                    selected = loaded?.genre == null,
                    onClick = { … },
                    modifier = requesterFor(0),
                )
                genres.forEachIndexed { index, bucket ->
                    MenuRow(
                        label = "${bucket.label} (${bucket.count})",
                        selected = loaded?.genre == bucket.value,
                        onClick = { … },
                        modifier = requesterFor(index + 1),
                    )
                }
            }
```

Language menu: identical shape. Sort menu: single `SORT_OPTIONS.forEachIndexed { index, (value, label) -> … }`, `requesterFor(index)`. Remove the now-unused `androidx.compose.foundation.lazy.items` import from both files.

- [ ] **Step 3: Build, install, verify on device**

Open Genre, Language and Sort on the Movies screen, and Subtitles and Speed in the Player. For each: the first row is highlighted the moment the menu opens, Up/Down walks every row, nothing behind the menu moves, Center applies, Back closes without leaving the screen. Open and close each one **five times** — this bug was intermittent, so a single success proves nothing.

- [ ] **Step 4: Run tests and commit**

---

## Task 3: Applying a filter must not throw focus to the nav rail

**Symptom (reported):** "After selecting a filter, the focus doesn't go back to the associated screen rather side rail focuses and background gets fetched the filtered items."

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/BrowseViewModel.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/browse/BrowseScreen.kt`

**Root cause:** two compounding problems.
1. `BrowseViewModel.load()` sets `_uiState.value = BrowseUiState.Loading` on **every** filter change. `BrowseScreen`'s `when (state)` then swaps the entire content — filter bar included — for `BrowseLoading()`, which contains nothing focusable. The focused node (the menu row) has just been removed as well, so Compose has no focusable left in the content area and falls back to the nav rail.
2. Nothing ever asks for focus back afterwards, so once the new results land the user is still stranded in the rail while the grid repopulates behind them — the "background gets fetched" half of the report.

- [ ] **Step 1: Keep the loaded shell during a refetch (`BrowseViewModel.kt`)**

Add a flag to `Loaded`:

```kotlin
    data class Loaded(
        val items: List<TitleCard>,
        val facets: BrowseFacets,
        val genre: String?,
        val language: String?,
        val sort: String,
        val nextCursor: String?,
        val isLoadingMore: Boolean = false,
        val isRefreshing: Boolean = false,
    ) : BrowseUiState
```

and stop discarding the previous state in `load()`:

```kotlin
    private fun load() {
        // A filter change keeps the current results on screen while the new ones are fetched.
        // Swapping the whole screen out for a spinner also removed every focusable in the
        // content area, which dumped focus into the nav rail.
        val previous = _uiState.value as? BrowseUiState.Loaded
        viewModelScope.launch {
            _uiState.value = previous?.copy(isRefreshing = true) ?: BrowseUiState.Loading
            _uiState.value = try {
                val response = safeCall(json) {
                    api.browse(type = lockedType, genre = genre, language = language, sort = sort, cursor = null)
                }
                BrowseUiState.Loaded(
                    items = response.items,
                    facets = response.facets,
                    genre = genre,
                    language = language,
                    sort = sort,
                    nextCursor = response.nextCursor,
                )
            } catch (e: ApiException) {
                BrowseUiState.Error(e.message ?: "Couldn't load titles.")
            } catch (_: Exception) {
                BrowseUiState.Error("Couldn't load titles.")
            }
        }
    }
```

- [ ] **Step 2: Return focus to the filter button on selection (`BrowseScreen.kt`)**

Each menu's `onClick` already closes the menu; make it hand focus back to the button that opened it. `FilterBar` owns the Language and Sort requesters internally, so lift all three into `BrowseScreen` and pass them down:

- In `BrowseScreen`, add `val languageFocusRequester = remember { FocusRequester() }` and `val sortFocusRequester = remember { FocusRequester() }` alongside the existing `genreFocusRequester`.
- Change `FilterBar`'s signature to accept `languageFocusRequester` and `sortFocusRequester` instead of creating its own, and use them in its `requesters` list and on the two buttons.
- In every menu row's `onClick`, after the existing calls, restore focus:

```kotlin
                        onClick = {
                            viewModel.setGenre(bucket.value)
                            genreMenuOpen = false
                            runCatching { genreFocusRequester.requestFocus() }
                        },
```

Do the same for the "All" rows and for the language (`languageFocusRequester`) and sort (`sortFocusRequester`) menus.

- [ ] **Step 3: Build, install, verify on device**

On Movies: open Genre, pick a value. The menu closes, the grid refreshes to the filtered set, the button label updates, and **focus is on the Genre button** — pressing Down immediately walks into the new results. The nav rail must never take focus. Repeat for Language and Sort.

- [ ] **Step 4: Run tests and commit**

---

## Task 4: Player has no timestamps

**Symptom (reported):** "The player has no timestamps."

**Files:** Modify `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt`

- [ ] **Step 1: Add a formatter (file-private, near `PLAYBACK_SPEEDS`)**

```kotlin
/** m:ss under an hour, h:mm:ss at or over it — the convention every TV player uses. */
private fun formatTimestamp(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}
```

- [ ] **Step 2: Render elapsed and total either side of the progress bar**

In `PlayerOverlay`, replace the bare `ProgressBar(...)` call inside the bottom `Column` with:

```kotlin
            ProgressBar(positionMs = positionMs, durationMs = durationMs, modifier = Modifier.fillMaxWidth())

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = formatTimestamp(positionMs), color = Ash, fontSize = 12.sp)
                Text(
                    text = if (session.isLive) "LIVE" else formatTimestamp(durationMs),
                    color = Ash,
                    fontSize = 12.sp,
                )
            }
```

`positionMs` and `durationMs` are already polled every 500 ms by `PlayerScreen`, so these update on their own. `durationMs` is `0` until ExoPlayer reports a duration, which formats as `0:00` — acceptable for the second or two before playback is ready.

- [ ] **Step 3: Build, install, verify on device**

Play any title: elapsed time on the left ticks upward, total duration on the right. Skip ±10s and confirm elapsed jumps by ten seconds. For a live channel the right-hand label reads `LIVE`.

- [ ] **Step 4: Run tests and commit**

---

## Task 5: Up on the D-pad should hide the player controls

**Symptom (reported):** "In player, from control's part we need hidden control when pressed upward on Dpad."

**Files:** Modify `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt`

**Root cause:** the root `onPreviewKeyEvent` treats every key as "user is interacting" and bumps `interactionTick`, which re-runs `LaunchedEffect(interactionTick)` and re-shows the controls. There is no path that hides them on demand.

- [ ] **Step 1: Add an Up-to-hide branch, ordered before the interaction bump**

In `PlayerScreen`'s root `Box` modifier, the handler becomes:

```kotlin
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                // Never swallow Back, even while "revealing" — it must always reach the
                // NavHost so it can pop back to the previous screen.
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

The overlay stays composed at `alpha(0f)` while hidden, so the Play/Pause button keeps focus and the next keypress reveals the controls again — the existing behaviour, unchanged.

- [ ] **Step 2: Build, install, verify on device**

In the Player: press any key to show the controls, then press Up — the controls disappear immediately and playback is unaffected. Press any key again — they come back, and that press does nothing else (no seek, no pause). Confirm Back still exits the player both while the controls are visible and while hidden.

- [ ] **Step 3: Run tests and commit**

---

## Task 6: Highlight colors on selection rows and chips

**Symptom (reported):** "The series details page's season picker, the player control (speed, subtitle), the movies/series page's filter selection view all have a color issue when highlighted."

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/NavigableMenu.kt` (`MenuRow`)
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/SeasonSelector.kt`

**Root cause:** Theme B. Both components draw their intended background with `Modifier.background(...)` and leave `Surface`'s `colors` at the default, whose `focusedContainerColor` is the theme's light `inverseSurface`. On focus the surface paints that light color over the modifier background, and the hard-coded light `Text` color then sits on a light field — the row reads as a blank white bar.

- [ ] **Step 1: Give `MenuRow` explicit state colors**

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

Drop the `MutableInteractionSource` / `collectIsFocusedAsState` / `.border(...)` / `.background(...)` plumbing — the colors now express focus. Add `androidx.tv.material3.ClickableSurfaceDefaults` to the imports and remove the ones that become unused.

- [ ] **Step 2: Apply the identical treatment to `SeasonSelector.kt`**

```kotlin
        items(seasons, key = { it.id }) { season ->
            val selected = season.id == selectedSeasonId
            Surface(
                onClick = { onSeasonSelected(season.id) },
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (selected) Brass else Night3,
                    contentColor = if (selected) Night else Bone,
                    focusedContainerColor = BrassHot,
                    focusedContentColor = Night,
                    pressedContainerColor = BrassHot,
                    pressedContentColor = Night,
                ),
                modifier = Modifier.clip(RoundedCornerShape(20.dp)),
            ) {
                Text(
                    text = "Season ${season.number}",
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
```

Keep the existing explanatory comment about why this is a `Surface` rather than a plain `clickable()`; it is still true and still load-bearing.

- [ ] **Step 3: Build, install, verify on device**

- Title Detail for a series: the selected season chip is brass with dark text; the focused chip is brighter brass with dark text; unfocused/unselected chips are dark with light text. All three are readable and visibly distinct.
- Player Subtitles and Speed menus: the focused row is brass with dark text, the selected-but-unfocused row is subtly darker than its neighbours, and **no row is ever a blank light bar**.
- Movies Genre/Language/Sort menus: same.

- [ ] **Step 4: Run tests and commit**

---

## Task 7: Nav rail highlight, and focus landing on the wrong item

**Symptom (reported):** "Navigation button's highlight is not working properly."

**Files:** Modify `apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt`

**Root cause:** two things, both observed on device (screenshot: drawer open on the Home screen, "Profile" rendered as a bright white pill while "Home" showed only a dim one).
1. Theme B — `NavigationDrawerItem` is left on default colors, so *focused* is a near-white pill while *selected* is a barely-visible tint. The two states read as the wrong way round: the inert Profile row looks like the active one.
2. Opening the drawer puts focus on the **last** item (Profile) rather than the current destination, so Down does nothing and the user appears stuck. This is what made the rail feel broken during testing.

- [ ] **Step 1: Give the rail items explicit state colors**

In `NavRail`, pass `colors` to both the destination items and the Profile item:

```kotlin
            NavigationDrawerItem(
                selected = currentRoute == destination.route,
                onClick = { … },
                colors = NavigationDrawerItemDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = Ash,
                    inactiveContentColor = Ash,
                    focusedContainerColor = Brass,
                    focusedContentColor = Night,
                    selectedContainerColor = Night3,
                    selectedContentColor = Bone,
                    focusedSelectedContainerColor = BrassHot,
                    focusedSelectedContentColor = Night,
                    pressedContainerColor = BrassHot,
                    pressedContentColor = Night,
                    pressedSelectedContainerColor = BrassHot,
                    pressedSelectedContentColor = Night,
                ),
                leadingContent = { Icon(imageVector = destination.icon, contentDescription = null) },
            ) {
                Text(text = destination.label)
            }
```

Drop the hard-coded `tint = Ash` on the Profile icon so it inherits `contentColor` like everything else. Add imports for `androidx.tv.material3.NavigationDrawerItemDefaults`, `androidx.compose.ui.graphics.Color`, `com.ott.tv.ui.theme.Brass`, `com.ott.tv.ui.theme.BrassHot`, `com.ott.tv.ui.theme.Bone`, `com.ott.tv.ui.theme.Night3`.

- [ ] **Step 2: Focus the current destination when the rail opens**

Attach a requester to the selected item and restore to it:

```kotlin
    val selectedItemFocusRequester = remember { FocusRequester() }
```

On the destination item, add to its modifier:

```kotlin
                modifier = if (currentRoute == destination.route) {
                    Modifier.focusRequester(selectedItemFocusRequester)
                } else {
                    Modifier
                },
```

and on the rail's `Column`, ask Compose to fall back to it when focus enters the group:

```kotlin
            .focusGroup()
            .focusRestorer { selectedItemFocusRequester }
```

`Modifier.focusRestorer(onRestoreFailed)` takes a lambda returning the `FocusRequester` to use when there is nothing to restore. **Verify this overload exists in the Compose version on the classpath** (`androidx.compose.foundation.focusRestorer`); `MainScaffold` already uses the no-argument form on `AppNavHost`. If the lambda overload is unavailable, fall back to a `LaunchedEffect` keyed on `drawerState.currentValue` that calls `runCatching { selectedItemFocusRequester.requestFocus() }` when the value is `DrawerValue.Open`.

- [ ] **Step 3: Build, install, verify on device**

Open the rail from Home, then from Movies, then from Series. Each time: focus lands on the destination you are currently on (not Profile), the focused row is brass with dark text, the current destination when *not* focused is a subtle dark pill, and Up/Down walks the whole list in both directions. Selecting a destination navigates and the rail closes.

- [ ] **Step 4: Run tests and commit**

---

## Task 8: Full-app regression pass

No code changes unless something fails.

- [ ] **Step 1: Walk every screen on the device and confirm nothing regressed**

- **Home** — rails scroll, hero Play starts playback, Continue-watching resumes at the right position.
- **Movies / Series** — everything in Tasks 1, 2, 3, 6.
- **Title Detail** — season chips (Task 6), episode list, Play, Watchlist toggle.
- **Player** — timestamps (Task 4), Up hides controls (Task 5), skip ±10s, subtitles and speed menus (Tasks 2 and 6), Back exits, progress heartbeats still POST to `/api/progress`.
- **Nav rail** — Task 7, from several different screens.
- `adb logcat` across the whole pass contains no `FocusRequester is not initialized` and no `FATAL EXCEPTION`.

- [ ] **Step 2: Fix anything that failed, then re-run this pass**

- [ ] **Step 3: Final commit**

---

## Out of scope for this round

Tracked here so they are not silently forgotten:

- **Audio-language selection** in the Player — the backend has no field for it and the web player has no equivalent, so there is no contract to build against. Revisit when the API grows one.
- **Search** — still a `StubScreen`.
- **Live TV** — still a `StubScreen`.
- **`NetworkConfig.BASE_URL` is a hard-coded constant.** It now points at `http://revera.ihub.live/api/`. It should become a build-variant `buildConfigField`, mirroring how `apps/web` reads `NEXT_PUBLIC_API_URL`, so debug builds can point at a local backend without editing source. This file is deliberately left uncommitted in this repo; check with the repo owner before changing that arrangement.

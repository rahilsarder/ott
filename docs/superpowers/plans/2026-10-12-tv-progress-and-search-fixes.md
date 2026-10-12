# TV Continue-Watching, Progress Reporting and Search Grid Fixes — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix three TV-app bugs: Carry on watching is stale until restart; progress isn't recorded when moving on to a new episode; the Search results grid scrolls to the middle instead of the top.

**Architecture:** A new app-scoped `ProgressReporter` singleton owns every progress heartbeat, so a save survives the player screen closing. Home and Title Detail can also wait for it before re-fetching. Home and Title Detail silently refresh whenever their screen resumes. The player reports at arrival, pause, end, exit and app-backgrounding, not only on its 15 s tick. The API keeps a just-started episode in Carry on watching. The shared `TitleGrid` replaces Compose's TV "pivot" scrolling with top-aligned scrolling.

**Tech Stack:** Kotlin, Jetpack Compose for Android TV (compose-foundation **1.10.3** at runtime, pulled up by `androidx.tv:tv-material:1.0.0` despite the 2024.06 BOM), Media3 ExoPlayer 1.4.1, Hilt, Retrofit; NestJS API with Vitest.

**Spec:** No separate spec. The root-cause investigation below (done on the MIBOX3 on 2026-10-12, with logcat and screenshots) is the spec, and the user approved the two product decisions noted in Global Constraints.

## Root causes (what each task fixes)

1. **Stale Carry on watching / Title Detail.** `HomeViewModel` and `TitleDetailViewModel` fetch once, in `init`. Home is the NavHost start destination, so its back-stack entry and ViewModel survive every trip to Title Detail and the player, and nothing ever re-fetches. The server is not the cause: `RailsService.home()` splices Continue Watching in fresh on every request. Device evidence: there was no second `GET /home` after returning from the player, the rail still showed "S1 E2", and Title Detail still showed "Resume S1 E2" after E2 was finished and E3 started.
2. **Progress not recorded around episode changes.** Repro: Alice in Borderland S1 E2 → skip to credits → "Play next episode" → leave E3 after ~9 s → cold restart. Result: the series vanished from Carry on watching.
   - (a) `PlayerScreen` only reports on a 15 s tick while `player.isPlaying`. There's no report at arrival, pause, end, exit or app-backgrounding. The tick at 13:57:05 was skipped while the player was buffering, the E2 player was released at 13:57:12 with no final report, and E3 got none.
   - (b) `PlayerViewModel.reportProgress` launches in `viewModelScope`. "Play next" (`popUpTo(WATCH_ROUTE) { inclusive = true }`) and Back clear that ViewModel immediately, cancelling any in-flight or final report.
   - (c) API `ProgressService.continueWatching` keeps only the newest row per title (`distinct: ['titleId']`), *then* drops it if under `RESUME_MIN_FRACTION` (2%). A just-started next episode therefore hides the whole series. This affects web too.
   - (d) Found during the repro: `shouldShowNextEpisodePrompt` is true while `durationSec == 0` (0 − 0 ≤ 60), so the "Play next episode" prompt appears the moment a new episode opens, before ExoPlayer knows the duration. A reflexive OK skips the episode the viewer just arrived at.
3. **Search grid starts mid-viewport.** Compose foundation 1.10.3 uses `PivotBringIntoViewSpec` by default on TV, which holds the focused row ~30% down the viewport. Every Down press therefore leaves the row above cut in half. Separately, `TitleGrid` has no top content padding, so the focused first-row poster's 1.08× focus scale is clipped at the grid's top edge. Watchlist uses the same `TitleGrid` and has the same defect.

## Global Constraints

- Carry on watching rule (user decision): **an episode counts from 0%**, so the newest started episode keeps its series in the rail. **Movies keep the 2% floor** (`RESUME_MIN_FRACTION`). Both keep the 95% ceiling (`RESUME_MAX_FRACTION`).
- Pending uncommitted work (user decision): **commit it first, as-is**, before any fix (Task 0).
- Never commit these pre-existing working-tree files: `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/NetworkConfig.kt` (machine-specific API URL), `.claude/launch.json`, anything under `apps/tv/app/src/debug/`, `docs/superpowers/plans/2026-09-15-tv-browse.md`.
- Work directly on `main`, no worktree. This repo is tested hardware-in-the-loop over `adb`, which needs the live tree.
- End every commit message with the `Co-Authored-By:` trailer your session's attribution instructions specify.
- Build/test with JDK 21: prefix Gradle with `JAVA_HOME=/opt/homebrew/opt/openjdk@21` (the default `java` is 1.8 and fails to configure the build).
- The device: `adb connect 192.168.10.180:5555` (MIBOX3, Android 9). If adb reports "No route to host" while the TV pings fine, run `adb kill-server && adb start-server` and connect again. The IP has changed before; ask the user if it's unreachable.
- The TV debug build talks to the **live** API at `http://revera.ihub.live/api/`. The API change in Task 6 only reaches the device after a deploy. **Do not deploy.** Ask the user, because deploying touches a live customer box.
- Debug builds log every API call line in logcat under tag `okhttp.OkHttpClient` (`--> POST …/api/progress`). That's how the player tasks are verified.
- Follow this codebase's focus rules in all new Compose code: a single `runCatching { requester.requestFocus() }` is enough only for content present from the first frame; never trust `requestFocus()` alone across an async boundary; read `hasFocus`, not `isFocused`, outside a `Surface`.

## Review Focus

1. **The focused Carry on watching card disappears on refresh** (E2's card is replaced by E3's when you come back). Focus must land on something visible, never nothing. Covered by a device check in Task 8.
2. **Holding or repeatedly pressing skip-forward** must not send one `/progress` request per seek. Buffering after a seek is not a pause. Covered by a device check in Task 3.
3. **Pressing the remote's Home button mid-episode, then reopening the app:** the resume point is where the viewer left, not up to 15 s earlier. Covered by a device check in Task 3.
4. **API unreachable when coming back to Home or Title Detail:** the screen keeps what it showed, with no error screen, and the refresh doesn't wait forever for a stuck progress save (2 s cap). Covered by unit tests in Tasks 1, 4 and 5.
5. **An episode played to its very end with no "Play next" press** is recorded as finished. Covered by a device check in Task 3 (the `STATE_ENDED` report).

---

### Task 0: Commit the pending work as-is

**Files (commit only, no edits):**
- `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt`
- `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/TitleDetailHero.kt`
- `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt`
- `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt`
- `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/NextEpisodePrompt.kt` (untracked)

- [ ] **Step 1: Confirm the tree builds and tests pass before committing**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 2: Commit the Title Detail Play/Resume fix**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/TitleDetailHero.kt
git commit -m "$(cat <<'EOF'
fix(tv): show Play for never-started movies, and Resume when there's progress

The API only sets TitleDetail.resume for a movie once it has watch
history, so a never-started but playable movie got no Play button at all.
The button now appears whenever the movie has a stream (mirroring the web
app's playHref fallback) and reads resume.label, so titles with progress
say "Resume" or "Resume S1 E4" instead of a fixed "Play".

<Co-Authored-By trailer>
EOF
)"
```

- [ ] **Step 3: Commit the next-episode prompt work**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/PlayerOverlay.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/components/NextEpisodePrompt.kt
git commit -m "$(cat <<'EOF'
feat(tv): move the next-episode offer into its own always-visible prompt

The prompt now sits outside the overlay's fade, takes focus when it
appears, and stays on screen after the controls hide, so the viewer
always chooses when to move on rather than the player advancing itself.

<Co-Authored-By trailer>
EOF
)"
```

- [ ] **Step 4: Confirm only the never-commit files remain**

Run: `git status --short`
Expected: only `.claude/launch.json`, `NetworkConfig.kt`, `apps/tv/app/src/debug/` and `docs/superpowers/plans/2026-09-15-tv-browse.md` (plus this plan file, if not yet committed).

---

### Task 1: `ProgressReporter` — app-scoped heartbeats

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/di/CoroutineScopeModule.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/data/progress/ProgressReporter.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/data/progress/ProgressReporterTest.kt`

**Interfaces:**
- Produces: `@ApplicationScope` qualifier; `class ProgressReporter(api: ApiService, json: Json, scope: CoroutineScope)` with `fun report(kind: String, id: String, positionSec: Int, durationSec: Int)` and `suspend fun awaitPending(timeoutMs: Long = 2_000)`.

- [ ] **Step 1: Write the failing tests**

Create `apps/tv/app/src/test/kotlin/com/ott/tv/data/progress/ProgressReporterTest.kt`:

```kotlin
package com.ott.tv.data.progress

import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.BrowseResponse
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.PlaybackSession
import com.ott.tv.data.model.Profile
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.SearchResponse
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import com.ott.tv.util.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var onReport: suspend (HeartbeatRequest) -> Unit = {},
) : ApiService {
    val reported = mutableListOf<HeartbeatRequest>()

    override suspend fun reportProgress(body: HeartbeatRequest) {
        onReport(body)
        reported.add(body)
    }

    override suspend fun home(): HomeResponse = TODO("unused")
    override suspend fun startDevicePairing(): DeviceStartResponse = TODO("unused")
    override suspend fun pollDevicePairing(body: DevicePollRequest): DevicePollResponse = TODO("unused")
    override suspend fun refresh(body: RefreshRequest): AuthResponse = TODO("unused")
    override suspend fun logout(body: RefreshRequest) = TODO("unused")
    override suspend fun me(): AuthUser = TODO("unused")
    override suspend fun profiles(): List<Profile> = TODO("unused")
    override suspend fun selectProfile(id: String): AuthResponse = TODO("unused")
    override suspend fun titleDetail(slug: String): TitleDetail = TODO("unused")
    override suspend fun browseByGenre(genre: String, perPage: Int) = TODO("unused")
    override suspend fun addToWatchlist(body: WatchlistRequest) = TODO("unused")
    override suspend fun removeFromWatchlist(titleId: String) = TODO("unused")
    override suspend fun createPlaybackSession(kind: String, id: String): PlaybackSession = TODO("unused")
    override suspend fun browse(
        type: String,
        genre: String?,
        language: String?,
        sort: String,
        cursor: String?,
        limit: Int,
    ): BrowseResponse = TODO("unused")
    override suspend fun search(q: String): SearchResponse = TODO("unused")
    override suspend fun watchlist(): List<TitleCard> = TODO("unused")
}

class ProgressReporterTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `report sends the heartbeat`() = runTest {
        val api = FakeApiService()
        val reporter = ProgressReporter(api, json, backgroundScope)

        reporter.report(kind = "episode", id = "e3", positionSec = 4, durationSec = 3000)
        advanceUntilIdle()

        assertEquals(listOf(HeartbeatRequest("episode", "e3", 4, 3000)), api.reported)
    }

    @Test
    fun `report drops a heartbeat whose duration is not known yet`() = runTest {
        val api = FakeApiService()
        val reporter = ProgressReporter(api, json, backgroundScope)

        reporter.report(kind = "episode", id = "e3", positionSec = 0, durationSec = 0)
        advanceUntilIdle()

        assertTrue(api.reported.isEmpty())
    }

    @Test
    fun `a failed heartbeat is swallowed`() = runTest {
        val api = FakeApiService(onReport = { throw IOException("offline") })
        val reporter = ProgressReporter(api, json, backgroundScope)

        reporter.report(kind = "movie", id = "m1", positionSec = 10, durationSec = 100)
        advanceUntilIdle()

        assertTrue(api.reported.isEmpty())
    }

    @Test
    fun `awaitPending waits for an in-flight heartbeat`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = FakeApiService(onReport = { gate.await() })
        val reporter = ProgressReporter(api, json, backgroundScope)
        reporter.report(kind = "episode", id = "e2", positionSec = 2990, durationSec = 3039)

        var finished = false
        launch { reporter.awaitPending(); finished = true }
        runCurrent()
        assertFalse(finished)

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(finished)
    }

    @Test
    fun `awaitPending gives up after its timeout`() = runTest {
        val api = FakeApiService(onReport = { awaitCancellation() })
        val reporter = ProgressReporter(api, json, backgroundScope)
        reporter.report(kind = "episode", id = "e2", positionSec = 10, durationSec = 100)

        var finished = false
        launch { reporter.awaitPending(timeoutMs = 2_000); finished = true }
        advanceTimeBy(1_999)
        runCurrent()
        assertFalse(finished)

        advanceTimeBy(2)
        runCurrent()
        assertTrue(finished)
    }
}
```

- [ ] **Step 2: Run them to verify they fail**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.data.progress.ProgressReporterTest" --console=plain`
Expected: compile failure, `Unresolved reference 'ProgressReporter'`.

- [ ] **Step 3: Add the application scope**

Create `apps/tv/app/src/main/kotlin/com/ott/tv/di/CoroutineScopeModule.kt`:

```kotlin
package com.ott.tv.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Lives as long as the process — for work that must outlive the screen that started it. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object CoroutineScopeModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
```

- [ ] **Step 4: Write `ProgressReporter`**

Create `apps/tv/app/src/main/kotlin/com/ott/tv/data/progress/ProgressReporter.kt`:

```kotlin
package com.ott.tv.data.progress

import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

private const val DEFAULT_AWAIT_TIMEOUT_MS = 2_000L

/**
 * Sends watch-progress heartbeats on the application scope rather than a screen's: the most
 * important one is sent as the player closes ("Play next episode", Back), and a request tied to
 * that screen's ViewModel was cancelled the moment the ViewModel was cleared.
 */
@Singleton
class ProgressReporter @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val pending = mutableSetOf<Job>()

    /** Best-effort. A heartbeat with no known duration is dropped: the server can't place it,
     *  and a 0-length row would never count as in progress anyway. */
    fun report(kind: String, id: String, positionSec: Int, durationSec: Int) {
        if (durationSec <= 0) return
        // LAZY so the job is registered before it can possibly finish — otherwise a fast
        // completion could run its removal before the add and leave a stale entry behind.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                safeCall(json) { api.reportProgress(HeartbeatRequest(kind, id, positionSec, durationSec)) }
            } catch (_: Exception) {
                // A missed heartbeat is not worth surfacing; the next one supersedes it.
            }
        }
        synchronized(pending) { pending += job }
        job.invokeOnCompletion { synchronized(pending) { pending -= job } }
        job.start()
    }

    /** Lets a screen re-fetch progress-derived data (Carry on watching, Resume) only after the
     *  save that changed it has landed. Capped, so a hung request can't stall the screen. */
    suspend fun awaitPending(timeoutMs: Long = DEFAULT_AWAIT_TIMEOUT_MS) {
        val inFlight = synchronized(pending) { pending.toList() }
        if (inFlight.isEmpty()) return
        withTimeoutOrNull(timeoutMs) { inFlight.joinAll() }
    }
}
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.data.progress.ProgressReporterTest" --console=plain`
Expected: `BUILD SUCCESSFUL`, 5 tests passed.

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/di/CoroutineScopeModule.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/data/progress/ProgressReporter.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/data/progress/ProgressReporterTest.kt
git commit -m "$(cat <<'EOF'
feat(tv): add an app-scoped ProgressReporter for watch-progress heartbeats

Heartbeats ran in the player's viewModelScope, which "Play next episode"
and Back cancel immediately — so the save that mattered most, the one as
the player closes, never reached the server. This runs them on a process-
lived scope instead, and lets screens wait (capped at 2s) for in-flight
saves before re-fetching progress-derived data.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 2: Route the player's heartbeats through `ProgressReporter`; don't offer "next episode" before the duration is known

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerViewModel.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/player/PlayerViewModelTest.kt`

**Interfaces:**
- Consumes: `ProgressReporter` (Task 1).
- Produces: `PlayerViewModel(api: ApiService, json: Json, progressReporter: ProgressReporter, savedStateHandle: SavedStateHandle)`; `reportProgress(positionSec: Int, durationSec: Int)` (signature unchanged); `shouldShowNextEpisodePrompt` now false while `durationSec <= 0`.

- [ ] **Step 1: Update the test file's construction and add the new tests**

In `PlayerViewModelTest.kt`:

1. Add these imports:

```kotlin
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.progress.ProgressReporter
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
```

2. Inside `class PlayerViewModelTest`, add this helper below `savedStateHandle(...)`:

```kotlin
    private fun TestScope.newViewModel(api: FakeApiService) =
        PlayerViewModel(api, json, ProgressReporter(api, json, backgroundScope), savedStateHandle())
```

3. Replace every `PlayerViewModel(api, json, savedStateHandle())` (10 occurrences) with `newViewModel(api)`.

4. Add these tests at the end of the class:

```kotlin
    @Test
    fun `a heartbeat still reaches the server after the player's ViewModel is cleared`() = runTest {
        val api = FakeApiService(sessionResult = { session() })
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        viewModel.reportProgress(positionSec = 2990, durationSec = 3039)
        viewModel.viewModelScope.cancel()
        advanceUntilIdle()

        assertEquals(1, api.reportedProgress.size)
        assertEquals(2990, api.reportedProgress.first().positionSec)
    }

    @Test
    fun `shouldShowNextEpisodePrompt is false while the duration is still unknown`() = runTest {
        val api = FakeApiService(sessionResult = { session(nextEpisodeId = "e2") })
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        assertFalse(viewModel.shouldShowNextEpisodePrompt(positionSec = 0, durationSec = 0))
    }
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.player.PlayerViewModelTest" --console=plain`
Expected: compile failure, because `PlayerViewModel` has no constructor taking a `ProgressReporter`.

- [ ] **Step 3: Implement**

In `PlayerViewModel.kt`:

1. Add the import `import com.ott.tv.data.progress.ProgressReporter`, and remove the now-unused `import com.ott.tv.data.model.HeartbeatRequest`.

2. Change the constructor to:

```kotlin
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    private val progressReporter: ProgressReporter,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
```

3. Replace the whole `reportProgress` function with:

```kotlin
    /** Hands off to ProgressReporter, whose scope outlives this ViewModel — the report sent as
     *  the player closes must still reach the server after this ViewModel is cleared. */
    fun reportProgress(positionSec: Int, durationSec: Int) {
        val session = (_uiState.value as? PlayerUiState.Loaded)?.session ?: return
        if (session.isLive) return
        progressReporter.report(session.kind, session.id, positionSec, durationSec)
    }
```

4. In `shouldShowNextEpisodePrompt`, add the guard as the first line of the body:

```kotlin
    fun shouldShowNextEpisodePrompt(positionSec: Int, durationSec: Int): Boolean {
        // Until ExoPlayer knows the duration both values are 0, and "0 - 0 <= lead" would put the
        // prompt over the first seconds of every newly opened episode.
        if (durationSec <= 0) return false
        val session = (_uiState.value as? PlayerUiState.Loaded)?.session ?: return false
        if (session.nextEpisodeId == null) return false
        val leadSec = session.creditsLeadSec ?: DEFAULT_CREDITS_LEAD_SEC
        return durationSec - positionSec <= leadSec
    }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.player.PlayerViewModelTest" --console=plain`
Expected: `BUILD SUCCESSFUL`, all tests pass, including the 2 new ones and the existing `reportProgress sends the exact heartbeat payload` and `reportProgress is skipped for a live session`.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerViewModel.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/player/PlayerViewModelTest.kt
git commit -m "$(cat <<'EOF'
fix(tv): keep player heartbeats alive past the player, and hold the next-episode prompt until the duration is known

reportProgress now goes through ProgressReporter, so a save made as the
player closes is no longer cancelled with its ViewModel. Separately, the
"Play next episode" prompt appeared the instant a new episode opened:
position and duration both start at 0, and 0 - 0 is within any credits
lead. It now waits for a real duration.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 3: Report progress at arrival, pause, end, exit and app-backgrounding

**Files:**
- Modify: `apps/tv/app/build.gradle.kts`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt`

**Interfaces:**
- Consumes: `PlayerViewModel.reportProgress(positionSec, durationSec)` (Task 2).

This is Compose and ExoPlayer wiring with no JVM-testable seam, so it's verified on the device through logcat (Step 5).

- [ ] **Step 1: Declare the lifecycle-compose dependency**

`LifecycleEventEffect` lives in `androidx.lifecycle:lifecycle-runtime-compose`. It's already on the classpath transitively (2.9.4), but don't rely on that. In `apps/tv/app/build.gradle.kts`, directly below the line `implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")`, add:

```kotlin
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
```

- [ ] **Step 2: Add the exit and background reports**

In `PlayerScreen.kt`, add the imports:

```kotlin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
```

Replace:

```kotlin
    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
```

with:

```kotlin
    val player = remember { ExoPlayer.Builder(context).build() }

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
```

- [ ] **Step 3: Add the arrival, pause and end reports**

Replace the whole listener block:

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

with:

```kotlin
    // Player listener, added once for the player's lifetime.
    //
    // It used to also advance to the next episode on STATE_ENDED. That is deliberately gone:
    // the content does not carry reliable end timing, so the player must never move on by
    // itself — the viewer always chooses, via the next-episode prompt, which stays on screen
    // once an episode reaches its end. Reaching the end is still *recorded*, below.
    DisposableEffect(player) {
        var reportedStart = false
        val listener = object : Player.Listener {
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
```

Leave the existing 15 s heartbeat `LaunchedEffect(loadedSession != null)` exactly as it is.

- [ ] **Step 4: Build and run the unit tests**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Verify on the device via logcat**

```bash
cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:installDebug --console=plain
ADB=/Users/rahil/Library/Android/sdk/platform-tools/adb; D=192.168.10.180:5555
$ADB -s $D logcat -c
$ADB -s $D shell am start -n com.ott.tv/.MainActivity
# watch only API calls (media segments use ExoPlayer's own HTTP stack, so they never appear here):
$ADB -s $D logcat -s okhttp.OkHttpClient:I | grep -E "/api/(progress|playback)"
```

Check each case; screenshot with `$ADB -s $D exec-out screencap -p > <scratch>/x.png`:
1. Open any series episode from Title Detail. A `POST /api/progress` appears within ~1 s of the video starting (arrival), not 15 s later.
2. Press Pause on the controls. One `POST /api/progress` appears.
3. With skip-forward focused, press OK 10 times quickly. **No** `/progress` per press (Review Focus 2); only the regular 15 s ticks continue.
4. Skip into the credits until the prompt appears, then press it. One `POST /api/progress` for the old episode appears just before `POST /api/playback/episode/<next id>` (the onDispose save), then an arrival report for the new episode once it plays.
5. In the new episode, check that the "Play next episode" prompt does **not** appear in the first seconds (Task 2's guard).
6. Mid-episode, press the remote's **Home** button. One `POST /api/progress` appears (ON_STOP, Review Focus 3).
7. Let an episode play to the very end (or skip to its last seconds and wait). One `POST /api/progress` appears at the end (Review Focus 5).

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/build.gradle.kts apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerScreen.kt
git commit -m "$(cat <<'EOF'
fix(tv): record progress at arrival, pause, end, exit and backgrounding

The player only reported on a 15s tick while actually playing, so leaving
a just-opened episode, or taking "Play next episode", or pressing the
remote's Home button lost everything since the last tick — and a new
episode left within 15s was never recorded at all. Matches the web
player, which also saves on unmount and when the page is hidden.

Buffering after a seek is deliberately not treated as a pause, so
holding skip-forward doesn't fire a request per press.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 4: Home refreshes silently when you come back to it

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeViewModel.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `ProgressReporter.awaitPending()` (Task 1); `lifecycle-runtime-compose` (Task 3).
- Produces: `HomeViewModel(api: ApiService, json: Json, progressReporter: ProgressReporter)`; `fun refresh()`.

- [ ] **Step 1: Update the test file and add the refresh tests**

In `HomeViewModelTest.kt`:

1. Add these imports:

```kotlin
import com.ott.tv.data.progress.ProgressReporter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
```

2. In `FakeApiService`, replace the line `override suspend fun reportProgress(body: HeartbeatRequest) = TODO("unused")` with:

```kotlin
    /** When set, a heartbeat hangs until it completes — stands in for a save still in flight. */
    var reportGate: CompletableDeferred<Unit>? = null
    override suspend fun reportProgress(body: HeartbeatRequest) {
        reportGate?.await()
    }
```

3. Inside `class HomeViewModelTest`, add the helper:

```kotlin
    private fun TestScope.newReporter(api: FakeApiService) = ProgressReporter(api, json, backgroundScope)
```

4. Replace each of the 4 occurrences of `HomeViewModel(api, json)` with `HomeViewModel(api, json, newReporter(api))`.

5. Add these tests at the end of the class:

```kotlin
    @Test
    fun `refresh swaps in fresh content without passing through Loading`() = runTest {
        val api = FakeApiService(result = { HomeResponse(billboard = billboard, rails = rails) })
        val viewModel = HomeViewModel(api, json, newReporter(api))
        advanceUntilIdle()

        val seen = mutableListOf<HomeUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect { seen += it } }
        api.result = { HomeResponse(billboard = billboard.copy(id = "t2"), rails = rails) }
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(seen.none { it is HomeUiState.Loading })
        assertEquals("t2", (viewModel.uiState.value as HomeUiState.Loaded).billboard?.id)
        assertEquals(2, api.homeCallCount)
    }

    @Test
    fun `a failed refresh keeps what is on screen`() = runTest {
        val api = FakeApiService(result = { HomeResponse(billboard = billboard, rails = rails) })
        val viewModel = HomeViewModel(api, json, newReporter(api))
        advanceUntilIdle()

        api.result = { throw IOException("offline") }
        viewModel.refresh()
        advanceUntilIdle()

        assertEquals("t1", (viewModel.uiState.value as HomeUiState.Loaded).billboard?.id)
    }

    @Test
    fun `refresh does nothing until the first load has finished`() = runTest {
        val api = FakeApiService(result = { HomeResponse(billboard = billboard, rails = rails) })
        val viewModel = HomeViewModel(api, json, newReporter(api))

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(1, api.homeCallCount)
    }

    @Test
    fun `refresh waits for an in-flight progress save before fetching`() = runTest {
        val api = FakeApiService(result = { HomeResponse(billboard = billboard, rails = rails) })
        val reporter = newReporter(api)
        val viewModel = HomeViewModel(api, json, reporter)
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        api.reportGate = gate
        reporter.report(kind = "episode", id = "e2", positionSec = 2990, durationSec = 3039)
        viewModel.refresh()
        runCurrent()
        assertEquals(1, api.homeCallCount)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, api.homeCallCount)
    }
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.home.HomeViewModelTest" --console=plain`
Expected: compile failure, because `HomeViewModel` has no 3-argument constructor and no `refresh`.

- [ ] **Step 3: Implement `refresh` in `HomeViewModel.kt`**

Replace the whole class body (from the constructor through the end of `load()`) with:

```kotlin
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    private val progressReporter: ProgressReporter,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            _uiState.value = fetch()
        }
    }

    /**
     * Re-fetches while keeping what's on screen — no skeleton, no lost focus — and keeps it on
     * failure. Home stays alive underneath every screen opened from it, so without this Carry on
     * watching only ever showed what was true at app launch. Waits for any progress save still in
     * flight (the one sent as the player closed) so the rail reflects it.
     */
    fun refresh() {
        if (_uiState.value !is HomeUiState.Loaded) return
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            progressReporter.awaitPending()
            val fresh = fetch()
            if (fresh is HomeUiState.Loaded) _uiState.value = fresh
        }
    }

    private suspend fun fetch(): HomeUiState = try {
        val home = safeCall(json) { api.home() }
        // Rails with nothing in them would render as a bare heading above a
        // gap — the server sends them for shelves a profile hasn't filled yet.
        HomeUiState.Loaded(
            billboard = home.billboard,
            rails = home.rails.filter {
                !it.titles.isNullOrEmpty() ||
                    !it.continueItems.isNullOrEmpty() ||
                    !it.channels.isNullOrEmpty()
            },
        )
    } catch (e: ApiException) {
        HomeUiState.Error(e.message ?: "Couldn't load home.")
    } catch (_: Exception) {
        HomeUiState.Error("Couldn't load home.")
    }
}
```

Add the imports `com.ott.tv.data.progress.ProgressReporter` and `kotlinx.coroutines.Job`.

- [ ] **Step 4: Trigger it on resume in `HomeScreen.kt`**

Add the imports `androidx.lifecycle.Lifecycle` and `androidx.lifecycle.compose.LifecycleEventEffect`. Directly below `val state by viewModel.uiState.collectAsState()`, add:

```kotlin
    // Home's entry stays alive under every screen opened from it; this is what brings Carry on
    // watching up to date on the way back. The resume during first composition is a no-op
    // (refresh() ignores calls until the first load has finished).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
```

- [ ] **Step 5: Run the tests to verify they pass**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.home.HomeViewModelTest" --console=plain`
Expected: `BUILD SUCCESSFUL`, all tests pass (the 4 existing plus 4 new).

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeViewModel.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt
git commit -m "$(cat <<'EOF'
fix(tv): refresh Home whenever it comes back into view

Home fetched once, at launch, and its back-stack entry outlives every
screen opened from it — so Carry on watching only updated after a
restart. It now re-fetches on every resume, in place (no skeleton, no
focus reset, old content kept on failure), after waiting for the
progress save the player sent as it closed.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 5: Title Detail refreshes silently when you come back to it

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModel.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt`

**Interfaces:**
- Consumes: `ProgressReporter.awaitPending()` (Task 1).
- Produces: `TitleDetailViewModel(api: ApiService, json: Json, progressReporter: ProgressReporter, savedStateHandle: SavedStateHandle)`; `fun refresh()`.

- [ ] **Step 1: Update the test file and add the refresh tests**

In `TitleDetailViewModelTest.kt`:

1. Add these imports:

```kotlin
import com.ott.tv.data.progress.ProgressReporter
import kotlinx.coroutines.test.TestScope
```

2. Inside `class TitleDetailViewModelTest`, add:

```kotlin
    private fun TestScope.newViewModel(api: FakeApiService) =
        TitleDetailViewModel(api, json, ProgressReporter(api, json, backgroundScope), savedStateHandle())
```

3. Replace every `TitleDetailViewModel(api, json, savedStateHandle())` (6 occurrences) with `newViewModel(api)`.

4. Add these tests at the end of the class:

```kotlin
    @Test
    fun `refresh picks up a new resume point and keeps more-like-this`() = runTest {
        val others = listOf(TitleCard(id = "t2", type = "MOVIE", slug = "s2", name = "Other"))
        val api = FakeApiService(
            detailResult = { detail(resume = Resume("episode", "e2", 600, "Resume S1 E2")) },
            browseResult = { Paginated(others, 1, 12, 1, 1) },
        )
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        api.detailResult = { detail(resume = Resume("episode", "e3", 0, "Play S1 E3")) }
        api.browseResult = { throw IOException("must not be re-fetched") }
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertEquals("Play S1 E3", state.detail.resume?.label)
        assertEquals(listOf("t2"), state.moreLikeThis.map { it.id })
    }

    @Test
    fun `a failed refresh keeps what is on screen`() = runTest {
        val api = FakeApiService(detailResult = { detail(resume = Resume("movie", "t1", 300, "Resume")) })
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        api.detailResult = { throw IOException("offline") }
        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertEquals("Resume", state.detail.resume?.label)
    }
```

- [ ] **Step 2: Run the tests to verify they fail**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.titledetail.TitleDetailViewModelTest" --console=plain`
Expected: compile failure, because there is no 4-argument constructor and no `refresh`.

- [ ] **Step 3: Implement**

In `TitleDetailViewModel.kt`:

1. Add the imports `com.ott.tv.data.progress.ProgressReporter` and `kotlinx.coroutines.Job`.

2. Change the constructor to:

```kotlin
@HiltViewModel
class TitleDetailViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    private val progressReporter: ProgressReporter,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
```

3. Add below `load()`:

```kotlin
    private var refreshJob: Job? = null

    /**
     * Re-fetches the detail in place when the screen comes back — after a viewer finishes E2 and
     * starts E3, the hero must say "Play S1 E3", not still "Resume S1 E2". Keeps "more like this"
     * (genre-based; watching doesn't change it) and keeps everything on failure. Waits for the
     * progress save the player sent as it closed, so the new resume point is already on the server.
     */
    fun refresh() {
        if (_uiState.value !is TitleDetailUiState.Loaded) return
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            progressReporter.awaitPending()
            try {
                val detail = safeCall(json) { api.titleDetail(slug) }
                val latest = _uiState.value as? TitleDetailUiState.Loaded ?: return@launch
                _uiState.value = latest.copy(detail = detail)
            } catch (_: Exception) {
                // Keep what's on screen; the next resume tries again.
            }
        }
    }
```

4. In `TitleDetailScreen.kt`, add the imports `androidx.lifecycle.Lifecycle` and `androidx.lifecycle.compose.LifecycleEventEffect`. Directly below `val state by viewModel.uiState.collectAsState()`, add:

```kotlin
    // Brings the Play/Resume label and episode progress up to date on the way back from the
    // player. The resume during first composition is a no-op (refresh() waits for the first load).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.titledetail.TitleDetailViewModelTest" --console=plain`
Expected: `BUILD SUCCESSFUL`, all tests pass.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModel.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt
git commit -m "$(cat <<'EOF'
fix(tv): refresh Title Detail when coming back from the player

Like Home, it fetched once and outlived every trip to the player, so it
kept saying "Resume S1 E2" after E2 was finished and E3 started. It now
re-fetches the detail in place on resume, keeping "more like this" and
keeping everything on failure.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 6: API — a just-started episode keeps its series in Carry on watching

**Files:**
- Modify: `apps/api/src/progress/progress.service.ts` (the `.filter` in `continueWatching`)
- Test: `apps/api/test/progress.service.spec.ts`

- [ ] **Step 1: Write the failing tests**

Add inside `describe('ProgressService.continueWatching', ...)` in `apps/api/test/progress.service.spec.ts`:

```ts
  it('keeps a just-started episode, so a series stays in the rail after moving on to it', async () => {
    const prisma = makePrisma([
      watchProgressRow({ titleId: 'series1', episodeId: 'ep2', updatedAt: new Date('2024-01-01'), positionSec: 600, durationSec: 3000 }),
      watchProgressRow({ titleId: 'series1', episodeId: 'ep3', updatedAt: new Date('2024-01-02'), positionSec: 0, durationSec: 3000 }),
    ]);

    const result = await new ProgressService(prisma, noopRedis).continueWatching('profile1');

    expect(result.map((r) => r.id)).toEqual(['ep3']);
    expect(result[0].percent).toBe(0);
  });

  it('still excludes an episode that has effectively finished', async () => {
    const prisma = makePrisma([
      watchProgressRow({ titleId: 'series1', episodeId: 'ep1', updatedAt: new Date(), positionSec: 2990, durationSec: 3000 }),
    ]);

    const result = await new ProgressService(prisma, noopRedis).continueWatching('profile1');

    expect(result).toEqual([]);
  });
```

- [ ] **Step 2: Run them to verify the first one fails**

Run: `cd apps/api && pnpm exec vitest run test/progress.service.spec.ts`
Expected: FAIL in `keeps a just-started episode…`, because `ep3` (0%) is dropped by the 2% floor and the result is `[]`. `still excludes an episode that has effectively finished` already passes.

- [ ] **Step 3: Implement**

In `apps/api/src/progress/progress.service.ts`, inside `continueWatching`, replace:

```ts
      .filter((row) => {
        const fraction = row.positionSec / row.durationSec;
        return fraction > RESUME_MIN_FRACTION && fraction < RESUME_MAX_FRACTION;
      })
```

with:

```ts
      .filter((row) => {
        const fraction = row.positionSec / row.durationSec;
        // An episode counts from its first second. After "Play next episode" the just-opened
        // episode is the newest row for its series, so the distinct above has already dropped
        // every earlier one; filtering it out here hid the whole series. Movies keep the floor,
        // so a few seconds of an accidental click don't put one in the rail.
        const pastFloor = row.episodeId ? true : fraction > RESUME_MIN_FRACTION;
        return pastFloor && fraction < RESUME_MAX_FRACTION;
      })
```

- [ ] **Step 4: Run the tests to verify they pass**

Run: `cd apps/api && pnpm exec vitest run test/progress.service.spec.ts`
Expected: 7 tests pass (5 existing, including `excludes items barely started or effectively finished` for movies, plus 2 new).

- [ ] **Step 5: Run the full API test suite**

Run: `cd apps/api && pnpm exec vitest run`
Expected: all test files pass.

- [ ] **Step 6: Commit**

```bash
git add apps/api/src/progress/progress.service.ts apps/api/test/progress.service.spec.ts
git commit -m "$(cat <<'EOF'
fix(api): keep a series in Continue Watching once its next episode starts

continueWatching keeps only the newest row per title and then dropped it
under 2% watched — so moving on to a new episode hid the whole series,
even when the previous one was left unfinished. Episodes now count from
0%; movies keep the 2% floor so an accidental click doesn't land one in
the rail. Applies to the web app too.

<Co-Authored-By trailer>
EOF
)"
```

**Do not deploy.** Tell the user the API change needs a deploy to `revera.ihub.live` before the TV shows it, and let them decide.

---

### Task 7: Search and Watchlist grid — scroll rows to the top, stop clipping the focused first row

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt` (full replacement below)

**Interfaces:**
- `TitleGrid(titles, onTitleClick, modifier, firstItemFocusRequester)` keeps its signature; Search and Watchlist need no changes.

This changes scroll behaviour only, so it's verified on the device (Step 3).

- [ ] **Step 1: Replace `TitleGrid.kt`**

```kotlin
package com.ott.tv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard

/** Room for a focused card's 1.08x scale to grow upward without being clipped by the grid. */
private val GridTopPadding = 16.dp

/**
 * A flat, non-paginated grid of title posters — for a screen with one capped page
 * of results (Search, Watchlist), as opposed to BrowseGrid's paginated one. Shared
 * between the two rather than duplicated: same three columns, same PosterCard, same
 * lack of a load-more callback.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TitleGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Search leaves this null: its keyboard holds initial focus, not the grid.
    // Watchlist passes one: its grid is the only focusable content on screen.
    firstItemFocusRequester: FocusRequester? = null,
) {
    // On TV, Compose's default scroll-into-view (PivotBringIntoViewSpec) holds the focused row
    // ~30% down the viewport, leaving the row above cut in half on every press. This lines the
    // focused row's top up with the grid's top instead, keeping GridTopPadding as a gap.
    val topGapPx = with(LocalDensity.current) { GridTopPadding.toPx() }
    val topAligned = remember(topGapPx) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                offset - topGapPx
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides topAligned) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(top = GridTopPadding, bottom = 48.dp),
            modifier = modifier,
        ) {
            itemsIndexed(titles, key = { _, title -> title.id }) { index, title ->
                PosterCard(
                    title = title,
                    onClick = { onTitleClick(title.slug) },
                    modifier = if (index == 0 && firstItemFocusRequester != null) {
                        Modifier.focusRequester(firstItemFocusRequester)
                    } else {
                        Modifier
                    },
                )
            }
        }
    }
}
```

If the compiler reports `@OptIn(ExperimentalFoundationApi::class)` as unnecessary (these APIs may be stable in 1.10.3), remove that annotation and its import. If it reports an opt-in requirement it doesn't cover, follow the compiler's named annotation.

- [ ] **Step 2: Build and run the unit tests**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Verify on the device**

Install (`./gradlew :app:installDebug`), open **Search**, type `TH` (≥ 6 rows of results), then press Right from the keyboard's right-most column into the grid. Screenshot after each step:
1. Entering the grid: the focused first poster is fully visible, with nothing cropped at its top edge.
2. Press Down: the newly focused row's top lines up near the top of the grid, and the row above scrolls fully out of view rather than being left half-cut.
3. Press Down twice more, then Up: each focused row lands at the top in the same position.
4. Press Left from a left-column poster: focus goes back to the keyboard (unchanged behaviour).
5. Open **Watchlist** (it uses the same grid) with ≥ 4 saved titles: the first poster has initial focus and isn't cropped, and Down behaves as in 2.

- [ ] **Step 4: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt
git commit -m "$(cat <<'EOF'
fix(tv): scroll Search and Watchlist results row-by-row from the top

On TV, Compose's default scroll-into-view holds the focused item about a
third of the way down, so every Down press left the row above cut in half
and the grid read as starting mid-screen. The grid now lines the focused
row up with its top. Adds top padding so the focused first-row poster's
focus scale is no longer clipped.

<Co-Authored-By trailer>
EOF
)"
```

---

### Task 8: End-to-end device verification and report

No code changes.

- [ ] **Step 1: Clean install, clear logcat, cold start**

```bash
cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:installDebug --console=plain
ADB=/Users/rahil/Library/Android/sdk/platform-tools/adb; D=192.168.10.180:5555
$ADB -s $D shell am force-stop com.ott.tv && $ADB -s $D logcat -c && $ADB -s $D shell am start -n com.ott.tv/.MainActivity
```

- [ ] **Step 2: Bug 1 — Home and Title Detail stay current**

1. From Home, open any Carry on watching card, resume it, watch ~20 s, and press Back twice to return to Home. Logcat shows a fresh `GET /api/home` *after* the player's last `POST /api/progress`, and the card's progress has moved.
2. Open a movie that's **not** in Carry on watching, play ~2 min (past 2% of a typical film), and go back to Home. The movie now appears in Carry on watching without restarting the app.
3. Review Focus 1: after returning to Home, press Down into Carry on watching and confirm a card holds the focus border. Then repeat the episode case below and confirm focus lands on a visible card even though the E2 card was replaced by E3.

- [ ] **Step 3: Bug 2 — moving on to a new episode**

1. Resume a series episode, skip into the credits, and take "Play next episode". The prompt does not reappear at the start of the new episode.
2. Leave the new episode after ~5 s with Back. Title Detail now reads **Play S? E{next}** or **Resume S? E{next}** (not the previous episode).
3. Back to Home. The client side is verified when logcat shows the arrival report for the new episode. The rail itself only shows the new episode once Task 6 is deployed (see Global Constraints). Until then, with the old server rule, a 0% episode may still hide the series. Report that as expected-until-deploy, not as a failure.

- [ ] **Step 4: Bug 3** — repeat Task 7 Step 3 on a clean start.

- [ ] **Step 5: Regression pass**

Nav rail (open from Home, Movies, Series, Watchlist, Search, Profile; each focuses its own destination); Movies/Series browse grids; Player controls and speed menu; Profile switch → picker → back.

- [ ] **Step 6: Logcat must be clean**

```bash
$ADB -s $D logcat -d | grep -E "FATAL EXCEPTION|FocusRequester is not initialized" ; echo "exit=$?"
```

Expected: no matches (`exit=1`).

- [ ] **Step 7: Report to the user**

List what was verified with evidence (logcat lines, screenshots), anything that didn't behave as specified, and the outstanding API deploy needed for Task 6 to reach the TV.

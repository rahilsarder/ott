# TV Profiles Section + Watchlist Nav Item Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wire up the TV app's inert "Profile" rail button into a real Switch-Profile/Sign-Out screen, and add a new "Watchlist" nav destination that lists saved titles.

**Architecture:** Two new nav destinations (`Destination.Profile`, `Destination.Watchlist`) rendered by the rail's existing loop. Profile reads/clears state already fully implemented in `SessionRepository`. Watchlist adds one new `ApiService` method (`GET /watchlist`) and a `WatchlistViewModel` following the exact `BrowseViewModel`/`SearchViewModel` shape already established. Both screens share a renamed, slightly generalized grid component (`TitleGrid`, moved from `SearchResultsGrid`) instead of a third near-duplicate.

**Tech Stack:** Kotlin, Jetpack Compose for Android TV (`androidx.tv:tv-material3`), Hilt DI, Retrofit + kotlinx.serialization, JUnit4 + `kotlinx-coroutines-test`.

## Global Constraints

- Profiles section is Switch-Profile + Sign-Out only — no create/edit/delete/avatar-picker UI (confirmed with user; that remains out of scope).
- `TitleGrid` (renamed from `SearchResultsGrid`) is shared by Search and Watchlist rather than duplicated — same 3-column, non-paginated `LazyVerticalGrid` of `PosterCard`.
- Watchlist's empty state reads exactly `"Nothing saved yet."` (mirrors web's `/my-list` page).
- `ApiService` is a single interface with no default implementations; every JVM test file with a `FakeApiService : ApiService` (`BrowseViewModelTest`, `HomeViewModelTest`, `TitleDetailViewModelTest`, `PlayerViewModelTest`) must get a `TODO("unused")` stub for any new interface method.
- Work happens directly on `main`, no worktree — this repo is used for live `adb` hardware-in-the-loop testing against a physical Android TV device, which needs the live working tree.
- Commits end with `Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>`.
- Three standing focus/rendering rules this codebase follows in all new Compose code:
  1. A tv-material3 `Surface`/`Button` paints its own container colour per interaction state over anything `Modifier.background()` drew.
  2. `FocusRequester.requestFocus()` returning without throwing does not mean focus landed; screens with content unconditionally present from the first frame use a single `runCatching { requester.requestFocus() }` in `LaunchedEffect` (see `BrowseScreen`'s `BrowseError`/`BrowseEmpty`); screens that cross an async/drawer-close boundary use the retry-per-frame + `onFocusChanged` pattern (see `SearchScreen`, `NavRail`).
  3. `Modifier.onFocusChanged` outside a `Surface`/`Button` reports `hasFocus`, not `isFocused`, for the container as a whole.

---

### Task 1: `SessionRepository.clearProfile()`

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/data/auth/SessionRepository.kt`

**Interfaces:**
- Produces: `SessionRepository.clearProfile(): Unit` — synchronous, no suspend. Sets `SessionState.profile = null` and clears the persisted `activeProfileId`. Consumed by `ProfileViewModel` in Task 2.

There is no existing test file for `SessionRepository` or for `ProfilePickerViewModel` (which has the identical dependency shape) — `TokenStore` requires a real Android `Context`/`EncryptedSharedPreferences` and isn't constructible in a plain JVM test. This is a pre-existing, structural gap in the codebase, not one this task introduces; `clearProfile()` is verified by compiling and by the device walkthrough in Task 7, consistent with how `ProfilePickerViewModel` (same shape) is verified today.

- [ ] **Step 1: Add `clearProfile()`**

In `SessionRepository.kt`, add this method after `selectProfile`/`applyProfileSelection` and before `signOut`:

```kotlin
    /** Returns to the "Who's watching?" picker without touching tokens or signing
     *  out — OttNavGraph's root gate falls back to ProfilePickerScreen as soon as
     *  profile is null. Also clears the persisted active-profile id: without that,
     *  a restart before picking a new profile would silently restore the one the
     *  viewer just left, exactly as applyApprovedPairing resets it on a fresh login. */
    fun clearProfile() {
        tokenStore.activeProfileId = null
        _state.value = _state.value.copy(profile = null)
    }
```

- [ ] **Step 2: Compile**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin --console=plain`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 3: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/data/auth/SessionRepository.kt
git commit -m "$(cat <<'EOF'
feat(tv): add SessionRepository.clearProfile for in-app profile switching

Mirrors signOut's reset shape but leaves the account session (user, tokens)
untouched — only the active profile and its persisted id are cleared, which
is all OttNavGraph's root gate needs to fall back to the existing "Who's
watching?" picker. No navigation call needed from the caller: the gate
already re-renders on SessionState.profile going null.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 2: Profile screen

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/profiles/ProfilePickerScreen.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/profiles/ProfileViewModel.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/profiles/ProfileScreen.kt`

**Interfaces:**
- Consumes: `SessionRepository.state: StateFlow<SessionState>` (has `.profile: Profile?`), `SessionRepository.clearProfile()` (Task 1), `SessionRepository.signOut(): suspend Unit` (already exists).
- Produces: `ProfileScreen(viewModel: ProfileViewModel = hiltViewModel())` — a `@Composable` taking no navigation callback (switching/signing out both work by SessionState changing, same as `ProfilePickerScreen`). Consumed by nav wiring in Task 6.

- [ ] **Step 1: Make `avatarColor` reusable**

`ProfilePickerScreen.kt` currently has `private fun avatarColor(key: String): Color`. `ProfileScreen.kt` (same package, `com.ott.tv.ui.profiles`) needs to call it — Kotlin's top-level `private` is file-private, not package-private, so this needs its visibility widened. Change:

```kotlin
private fun avatarColor(key: String): Color = when (key) {
```

to:

```kotlin
internal fun avatarColor(key: String): Color = when (key) {
```

- [ ] **Step 2: Compile to confirm the visibility change alone is safe**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin --console=plain`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 3: Create `ProfileViewModel.kt`**

```kotlin
package com.ott.tv.ui.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.auth.SessionRepository
import com.ott.tv.data.model.Profile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val session: SessionRepository,
) : ViewModel() {

    val profile: StateFlow<Profile?> = session.state
        .map { it.profile }
        .stateIn(viewModelScope, SharingStarted.Eagerly, session.state.value.profile)

    /** Synchronous — SessionRepository.clearProfile() does no I/O, just an
     *  in-memory + SharedPreferences write, so this needs no coroutine. */
    fun switchProfile() {
        session.clearProfile()
    }

    fun signOut() {
        viewModelScope.launch { session.signOut() }
    }
}
```

- [ ] **Step 4: Create `ProfileScreen.kt`**

```kotlin
package com.ott.tv.ui.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.data.model.Profile
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsState()

    // Single-attempt, not the retry-per-frame pattern: this screen's content
    // (both buttons) is unconditionally present from the first frame, the same
    // shape as BrowseScreen's BrowseError/BrowseEmpty, which use the same call.
    val switchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { switchFocusRequester.requestFocus() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(top = 32.dp, bottom = 16.dp, start = NavRailContentInset),
    ) {
        Text(
            text = "Profile",
            color = Bone,
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 32.dp),
        )

        val current = profile
        if (current != null) {
            ProfileSummary(profile = current)
            Spacer(modifier = Modifier.height(32.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = viewModel::switchProfile,
                modifier = Modifier.focusRequester(switchFocusRequester),
            ) { Text(text = "Switch Profile") }
            Button(onClick = viewModel::signOut) { Text(text = "Sign Out") }
        }
    }
}

/** Not focusable: identical avatar rendering to ProfilePickerScreen.ProfileTile,
 *  minus the Surface/onClick — this is a passive summary, not a pickable tile. */
@Composable
private fun ProfileSummary(profile: Profile, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(avatarColor(profile.avatarKey)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = profile.name.take(1).uppercase(),
                color = Night,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(text = profile.name, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }
}
```

- [ ] **Step 5: Compile**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin --console=plain`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/profiles/
git commit -m "$(cat <<'EOF'
feat(tv): add the Profile screen (switch profile / sign out)

Switch Profile calls SessionRepository.clearProfile() (previous task) and
does nothing else — the root nav gate already falls back to the existing
"Who's watching?" picker the instant SessionState.profile goes null, so
there is no navigation to wire up here. Sign Out reuses the fully-working
SessionRepository.signOut() this app has had since auth was first built.

Reuses ProfilePickerScreen's avatar-circle rendering (now internal instead
of private) rather than a second copy of the same avatarKey-to-colour map.

Not wired into the nav rail yet — that lands with Destination.Profile in a
later task, once Watchlist exists too and both can be wired in one pass.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 3: `GET /watchlist` on `ApiService`

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt`
- Modify: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/browse/BrowseViewModelTest.kt`
- Modify: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt`
- Modify: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt`
- Modify: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/player/PlayerViewModelTest.kt`

**Interfaces:**
- Produces: `ApiService.watchlist(): suspend List<TitleCard>` (GET `/watchlist`, no params — the API returns a flat, uncapped `TitleCard[]`, not `Paginated<TitleCard>`). Consumed by `WatchlistViewModel` in Task 4.

- [ ] **Step 1: Add the method to `ApiService.kt`**

Add after `removeFromWatchlist`:

```kotlin
    /** Flat, not Paginated<TitleCard> — the API returns the whole watchlist in one
     *  response, unlike catalog/browse's cursor-paginated shape. */
    @GET("watchlist")
    suspend fun watchlist(): List<TitleCard>
```

- [ ] **Step 2: Add the stub to all four `FakeApiService` test doubles**

In each of `BrowseViewModelTest.kt`, `HomeViewModelTest.kt`, `TitleDetailViewModelTest.kt`, `PlayerViewModelTest.kt`, add this line immediately after the existing `override suspend fun search(q: String): SearchResponse = TODO("unused")` line, inside that file's `private class FakeApiService : ApiService { ... }`:

```kotlin
    override suspend fun watchlist(): List<TitleCard> = TODO("unused")
```

(`TitleCard` is already imported in all four files.)

- [ ] **Step 3: Run each affected test suite to confirm they still compile and pass**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`, all existing tests green (this task adds no new test — it only keeps the four fakes implementing the full interface).

- [ ] **Step 4: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/browse/BrowseViewModelTest.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/player/PlayerViewModelTest.kt
git commit -m "$(cat <<'EOF'
feat(tv): add GET /watchlist to ApiService

TV already has add/remove but never gained a way to list the watchlist
itself. The API and web app both already support this; TV was the one
side missing it. Flat List<TitleCard>, not Paginated — the endpoint
returns the whole thing in one response.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 4: `WatchlistViewModel`

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModel.kt`
- Create: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModelTest.kt`

**Interfaces:**
- Consumes: `ApiService.watchlist()` (Task 3), `com.ott.tv.data.api.safeCall`, `com.ott.tv.data.api.ApiException` (both already exist, used identically by `SearchViewModel`/`BrowseViewModel`).
- Produces: `sealed interface WatchlistUiState { Loading; data class Loaded(val titles: List<TitleCard>); data class Error(val message: String) }`, `WatchlistViewModel.uiState: StateFlow<WatchlistUiState>`, `WatchlistViewModel.load()`. Consumed by `WatchlistScreen` in Task 5.

- [ ] **Step 1: Write the failing test**

Create `apps/tv/app/src/test/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModelTest.kt`:

```kotlin
package com.ott.tv.ui.watchlist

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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var result: () -> List<TitleCard>,
) : ApiService {
    override suspend fun watchlist(): List<TitleCard> = result()

    override suspend fun startDevicePairing(): DeviceStartResponse = TODO("unused")
    override suspend fun pollDevicePairing(body: DevicePollRequest): DevicePollResponse = TODO("unused")
    override suspend fun refresh(body: RefreshRequest): AuthResponse = TODO("unused")
    override suspend fun logout(body: RefreshRequest) = TODO("unused")
    override suspend fun me(): AuthUser = TODO("unused")
    override suspend fun profiles(): List<Profile> = TODO("unused")
    override suspend fun selectProfile(id: String): AuthResponse = TODO("unused")
    override suspend fun home(): HomeResponse = TODO("unused")
    override suspend fun titleDetail(slug: String): TitleDetail = TODO("unused")
    override suspend fun browseByGenre(genre: String, perPage: Int) = TODO("unused")
    override suspend fun addToWatchlist(body: WatchlistRequest) = TODO("unused")
    override suspend fun removeFromWatchlist(titleId: String) = TODO("unused")
    override suspend fun createPlaybackSession(kind: String, id: String): PlaybackSession = TODO("unused")
    override suspend fun reportProgress(body: HeartbeatRequest) = TODO("unused")

    override suspend fun browse(
        type: String,
        genre: String?,
        language: String?,
        sort: String,
        cursor: String?,
        limit: Int,
    ): BrowseResponse = TODO("unused")

    override suspend fun search(q: String): SearchResponse = TODO("unused")
}

class WatchlistViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun card(id: String) = TitleCard(id = id, type = "MOVIE", slug = id, name = id)

    @Test
    fun `loads and shows the watchlist`() = runTest {
        val api = FakeApiService(result = { listOf(card("t1"), card("t2")) })
        val viewModel = WatchlistViewModel(api, json)

        advanceUntilIdle()

        val state = viewModel.uiState.value as WatchlistUiState.Loaded
        assertEquals(listOf("t1", "t2"), state.titles.map { it.id })
    }

    @Test
    fun `an empty watchlist is still Loaded, not Error`() = runTest {
        val api = FakeApiService(result = { emptyList() })
        val viewModel = WatchlistViewModel(api, json)

        advanceUntilIdle()

        val state = viewModel.uiState.value as WatchlistUiState.Loaded
        assertTrue(state.titles.isEmpty())
    }

    @Test
    fun `surfaces a failure as Error`() = runTest {
        val api = FakeApiService(result = { throw IOException("boom") })
        val viewModel = WatchlistViewModel(api, json)

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is WatchlistUiState.Error)
    }

    @Test
    fun `load retries after a failure`() = runTest {
        var shouldFail = true
        val api = FakeApiService(result = { if (shouldFail) throw IOException("boom") else listOf(card("t1")) })
        val viewModel = WatchlistViewModel(api, json)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is WatchlistUiState.Error)

        shouldFail = false
        viewModel.load()
        advanceUntilIdle()

        val state = viewModel.uiState.value as WatchlistUiState.Loaded
        assertEquals(listOf("t1"), state.titles.map { it.id })
    }
}
```

- [ ] **Step 2: Run it to verify it fails**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.watchlist.WatchlistViewModelTest" --console=plain`
Expected: FAIL — `WatchlistViewModel`/`WatchlistUiState` unresolved reference.

- [ ] **Step 3: Write the implementation**

Create `apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModel.kt`:

```kotlin
package com.ott.tv.ui.watchlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface WatchlistUiState {
    data object Loading : WatchlistUiState
    data class Loaded(val titles: List<TitleCard>) : WatchlistUiState
    data class Error(val message: String) : WatchlistUiState
}

@HiltViewModel
class WatchlistViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow<WatchlistUiState>(WatchlistUiState.Loading)
    val uiState: StateFlow<WatchlistUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = WatchlistUiState.Loading
            _uiState.value = try {
                WatchlistUiState.Loaded(safeCall(json) { api.watchlist() })
            } catch (e: ApiException) {
                WatchlistUiState.Error(e.message ?: "Couldn't load your watchlist.")
            } catch (_: Exception) {
                WatchlistUiState.Error("Couldn't load your watchlist.")
            }
        }
    }
}
```

- [ ] **Step 4: Run it to verify it passes**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.watchlist.WatchlistViewModelTest" --console=plain`
Expected: `BUILD SUCCESSFUL`, 4 tests passed.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModel.kt \
        apps/tv/app/src/test/kotlin/com/ott/tv/ui/watchlist/WatchlistViewModelTest.kt
git commit -m "$(cat <<'EOF'
feat(tv): add WatchlistViewModel

Same Loading/Loaded/Error shape as SearchViewModel and BrowseViewModel —
an empty watchlist is a normal Loaded state, not an error, exactly like an
empty search result set. load() is re-callable so the eventual screen can
offer retry after a failure the same way BrowseScreen already does.

Not wired into any screen yet.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 5: Shared `TitleGrid` + Watchlist screen

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt`
- Delete: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/components/SearchResultsGrid.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/SearchScreen.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistScreen.kt`

**Interfaces:**
- Consumes: `WatchlistViewModel`/`WatchlistUiState` (Task 4), `com.ott.tv.ui.home.components.PosterCard` (already exists).
- Produces: `TitleGrid(titles, onTitleClick, modifier, firstItemFocusRequester: FocusRequester? = null)`, `WatchlistScreen(onTitleClick, viewModel)`. `WatchlistScreen` consumed by nav wiring in Task 6.

- [ ] **Step 1: Create `TitleGrid.kt`**

This is `SearchResultsGrid` moved and given one new optional parameter: Search's keyboard already holds initial focus so it passes nothing, but Watchlist's grid is the only focusable content on its screen and needs the same forced-first-item-focus `BrowseGrid` already does (`itemsIndexed`, index 0 only) — `BrowseGrid` itself isn't reused because its pagination (`onNearEnd`, `LOAD_MORE_ROW_THRESHOLD`) doesn't apply to either Search's or Watchlist's flat, single-page responses.

Create `apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt`:

```kotlin
package com.ott.tv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.home.components.PosterCard

/**
 * A flat, non-paginated grid of title posters — for a screen with one capped page
 * of results (Search, Watchlist), as opposed to BrowseGrid's paginated one. Shared
 * between the two rather than duplicated: same three columns, same PosterCard, same
 * lack of a load-more callback.
 */
@Composable
fun TitleGrid(
    titles: List<TitleCard>,
    onTitleClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    // Search leaves this null: its keyboard holds initial focus, not the grid.
    // Watchlist passes one: its grid is the only focusable content on screen.
    firstItemFocusRequester: FocusRequester? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        contentPadding = PaddingValues(bottom = 48.dp),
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
```

- [ ] **Step 2: Delete the old file**

```bash
git rm apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/components/SearchResultsGrid.kt
```

- [ ] **Step 3: Update `SearchScreen.kt`'s import and call site**

In `apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/SearchScreen.kt`, change:

```kotlin
import com.ott.tv.ui.search.components.SearchResultsGrid
```

to:

```kotlin
import com.ott.tv.ui.components.TitleGrid
```

and change:

```kotlin
                            SearchResultsGrid(titles = current.titles, onTitleClick = onTitleClick)
```

to:

```kotlin
                            TitleGrid(titles = current.titles, onTitleClick = onTitleClick)
```

(No `firstItemFocusRequester` passed — stays `null`, unchanged behavior: the keyboard still holds initial focus.)

- [ ] **Step 4: Create `WatchlistScreen.kt`**

Create `apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistScreen.kt`:

```kotlin
package com.ott.tv.ui.watchlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.components.TitleGrid
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun WatchlistScreen(
    onTitleClick: (String) -> Unit,
    viewModel: WatchlistViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val firstItemFocusRequester = remember { FocusRequester() }

    // Same single-attempt-once-loaded pattern as BrowseScreen: the grid's first
    // item is guaranteed composed the moment there is at least one title.
    val loadedTitleCount = (state as? WatchlistUiState.Loaded)?.titles?.size ?: 0
    LaunchedEffect(loadedTitleCount > 0) {
        if (loadedTitleCount > 0) runCatching { firstItemFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        Column(modifier = Modifier.padding(top = 32.dp, bottom = 16.dp)) {
            Text(
                text = "Watchlist",
                color = Bone,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = NavRailContentInset, bottom = 20.dp),
            )

            when (val current = state) {
                is WatchlistUiState.Loading -> WatchlistHint("Loading…")
                is WatchlistUiState.Error -> WatchlistHint(current.message)
                is WatchlistUiState.Loaded -> if (current.titles.isEmpty()) {
                    WatchlistHint("Nothing saved yet.")
                } else {
                    TitleGrid(
                        titles = current.titles,
                        onTitleClick = onTitleClick,
                        firstItemFocusRequester = firstItemFocusRequester,
                        modifier = Modifier.padding(start = NavRailContentInset, end = 48.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WatchlistHint(text: String) {
    Text(
        text = text,
        color = Ash,
        fontSize = 14.sp,
        modifier = Modifier.padding(start = NavRailContentInset),
    )
}
```

- [ ] **Step 5: Compile + run the full unit test suite**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`, all tests green (confirms the Search import/call-site change didn't break `SearchViewModelTest` or anything else).

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/components/TitleGrid.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/components/SearchResultsGrid.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/search/SearchScreen.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/watchlist/WatchlistScreen.kt
git commit -m "$(cat <<'EOF'
feat(tv): add the Watchlist screen, sharing Search's results grid

SearchResultsGrid becomes TitleGrid in a new shared ui/components package:
Watchlist's needs (flat list, no pagination) are identical to Search's, so
this is the one case where reusing beats a third near-duplicate of
BrowseGrid. The one behavioral difference — Watchlist's grid is the only
focusable content on its screen, unlike Search's keyboard-holds-focus case
— is a new optional firstItemFocusRequester parameter that Search simply
doesn't pass.

Not wired into the nav rail yet.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 6: Nav wiring

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt`

**Interfaces:**
- Consumes: `ProfileScreen` (Task 2), `WatchlistScreen` (Task 5).

- [ ] **Step 1: Add the two new destinations**

In `Destinations.kt`, add imports for the two new icons:

```kotlin
import androidx.compose.material.icons.filled.Bookmark
```
```kotlin
import androidx.compose.material.icons.filled.Person
```

(alongside the existing `Home`, `LiveTv`, `Movie`, `Search`, `VideoLibrary` icon imports), and change the enum from:

```kotlin
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Live("live", "Live", Icons.Filled.LiveTv),
    Movies("movies", "Movies", Icons.Filled.Movie),
    Series("series", "Series", Icons.Filled.VideoLibrary),
    Search("search", "Search", Icons.Filled.Search),
}
```

to:

```kotlin
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Live("live", "Live", Icons.Filled.LiveTv),
    Movies("movies", "Movies", Icons.Filled.Movie),
    Series("series", "Series", Icons.Filled.VideoLibrary),
    Watchlist("watchlist", "Watchlist", Icons.Filled.Bookmark),
    Search("search", "Search", Icons.Filled.Search),
    /** Rendered separately, pinned to the rail's bottom — see NavRail. */
    Profile("profile", "Profile", Icons.Filled.Person),
}
```

- [ ] **Step 2: Collapse the hardcoded Profile row into the same loop**

In `MainScaffold.kt`'s `NavRail`, every difference between a normal loop item and the old hardcoded bottom block (selected-state colors, click-to-navigate, icon/label source) disappears now that Profile is a real `Destination` with a real route — so the loop can render it too, with one `Spacer` inserted right before it to keep it visually pinned to the bottom exactly as before.

Change:

```kotlin
        Destination.entries.forEach { destination ->
            val isSelected = currentRoute == destination.route
```

to:

```kotlin
        Destination.entries.forEach { destination ->
            // Keeps Profile visually pinned to the rail's bottom, same as before it
            // was a real destination — everything else about rendering it is now
            // identical to every other item, so one Spacer is the only special case.
            if (destination == Destination.Profile) {
                Spacer(modifier = Modifier.weight(1f))
            }
            val isSelected = currentRoute == destination.route
```

Then delete the entire old hardcoded block that sits after the `Destination.entries.forEach { ... }` loop and before the `Column`'s closing brace — remove this exactly, verbatim:

```kotlin
        // Focusable but inert this milestone — profile switching and sign-out
        // belong to a later settings pass. Present now so the rail's final
        // layout does not shift when they land.
        NavigationDrawerItem(
            selected = false,
            // Same fix as the destinations above: this item is a no-op today, so without an
            // explicit close here it left the rail stuck open exactly like clicking the
            // currently selected destination did.
            onClick = {
                drawerState.setValue(DrawerValue.Closed)
                contentFocusRequester.requestFocus()
            },
            colors = NavigationDrawerItemDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = Bone,
                inactiveContentColor = Bone,
                focusedContainerColor = Brass,
                focusedContentColor = Night,
                pressedContainerColor = BrassHot,
                pressedContentColor = Night,
            ),
            leadingContent = {
                Icon(imageVector = Icons.Filled.Person, contentDescription = null)
            },
        ) {
            Text(text = "Profile")
        }
```

Finally, remove the two now-unused imports this leaves behind:

```kotlin
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
```

(`Icon`/`Icons.Filled.Person` are no longer referenced directly in `MainScaffold.kt` — the icon now comes from `destination.icon`.)

- [ ] **Step 3: Add the two new routes to `AppNavHost`**

Add these imports:

```kotlin
import com.ott.tv.ui.profiles.ProfileScreen
import com.ott.tv.ui.watchlist.WatchlistScreen
```

Add these two `composable` blocks to `AppNavHost`, after the existing `Destination.Search.route` block:

```kotlin
        composable(Destination.Watchlist.route) {
            WatchlistScreen(onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
        }
        composable(Destination.Profile.route) {
            ProfileScreen()
        }
```

- [ ] **Step 4: Compile + run the full unit test suite**

Run: `cd apps/tv && JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:compileDebugKotlin :app:testDebugUnitTest --console=plain`
Expected: `BUILD SUCCESSFUL`, all tests green.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt \
        apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt
git commit -m "$(cat <<'EOF'
feat(tv): wire Watchlist and Profile into the nav rail

Watchlist joins the regular row of destinations, between Series and
Search. Profile was already visually pinned to the rail's bottom by a
hand-rolled duplicate of the loop's own item-rendering code, written back
when it had no real route to point at — now that it does, that duplicate
collapses into the same Destination.entries loop as everything else, with
a single Spacer keeping its position unchanged.

Co-Authored-By: Claude Sonnet 5 <noreply@anthropic.com>
EOF
)"
```

---

### Task 7: Device verification

No code changes — this task installs the build and walks both new screens plus a regression pass on `adb`-connected hardware, per this project's established practice for every TV milestone.

- [ ] **Step 1: Install a clean debug build**

```bash
cd apps/tv
JAVA_HOME=/opt/homebrew/opt/openjdk@21 ./gradlew :app:installDebug --console=plain
```

- [ ] **Step 2: Clear logcat, launch, and walk the Profile screen**

```bash
ADB=/Users/rahil/Library/Android/sdk/platform-tools/adb
DEV=$($ADB devices | awk 'NR==2{print $1}')
$ADB -s "$DEV" logcat -c
$ADB -s "$DEV" shell am start -n com.ott.tv/.MainActivity
```

Checklist (screenshot after each step to confirm):
1. Open the nav rail, navigate down to "Profile", select it — screen shows the current profile's avatar + name, "Switch Profile" focused by default (brass border), no forced keypress needed.
2. Press OK on "Switch Profile" — lands on the existing "Who's watching?" picker, current profile no longer pre-selected as active.
3. Pick a profile again from the picker — back in `MainScaffold` at Home.
4. Re-open the nav rail — Profile row still present, still opens the same screen.
5. From Profile, press OK on "Sign Out" — lands on the pairing/sign-in screen (`PairingScreen`), confirming `signOut()` still works unchanged.
6. Re-pair/sign in again to continue testing.

- [ ] **Step 3: Walk the Watchlist screen**

Checklist:
1. From Title Detail on a title *not* already on the watchlist, press "+ Watchlist" to add it.
2. Open the nav rail, select "Watchlist" (between Series and Search) — the added title appears in the grid, first poster focused by default with no forced keypress.
3. Press OK on that poster — opens its Title Detail, and the button now reads "✓ In List".
4. Back to Watchlist, remove that same title from its Title Detail (toggle again), return to Watchlist — confirm it refetches and the title is gone (may need to re-enter the screen, since `WatchlistViewModel` loads once via `init`).
5. If the watchlist is now empty: confirm the hint reads exactly "Nothing saved yet."
6. Left from the leftmost poster column — same as Browse/Search, should open the nav rail, not get stuck.

- [ ] **Step 4: Full regression pass**

Walk Home (rails + poster → Title Detail), Movies/Series browse, Search (full flow), Player (play, controls, speed menu) — confirming nothing in the nav-rail restructuring (Task 6) broke any existing destination's selection-highlighting or focus behavior.

- [ ] **Step 5: Confirm logcat is clean**

```bash
$ADB -s "$DEV" logcat -d | grep -iE "FATAL EXCEPTION|FocusRequester is not initialized|AndroidRuntime" | grep -v "com.android.commands.input"
```

Expected: no matches (the `com.android.commands.input` exclusion filters out the harmless `adb shell input keyevent` process-start noise already seen in this project's logs, not app crashes).

- [ ] **Step 6: Report to the user**

Summarize what was verified (Profile switch/sign-out round trip, Watchlist add/view/open/remove/empty-state, regression pass), with any findings.

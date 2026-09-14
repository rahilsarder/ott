# Android TV Title Detail Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace `TitleStubScreen` with a real Title Detail screen in `apps/tv` — hero, cast/crew, seasons/episodes, watchlist toggle, more-like-this — plus a minimal `PlayerStub` so every Play button in the app has a real destination.

**Architecture:** Same layered pattern as Milestone 2's Home screen: a Hilt `ViewModel` with a sealed `UiState` fetches from `ApiService`, a `LazyColumn`-of-sections `Composable` renders it, small focused presentational components render each section. New Retrofit endpoints and `@Serializable` models are added following the exact shape already proven by `HomeResponse`/`HomeViewModel`.

**Tech Stack:** Kotlin, Jetpack Compose for TV (`androidx.tv.material3`), Hilt, Retrofit + kotlinx.serialization, Coil, JUnit4 + kotlinx-coroutines-test.

## Global Constraints

- Standard Compose Foundation `LazyColumn`/`LazyRow`, never `androidx.tv.foundation`'s Tv-prefixed lazy lists — that artifact ships none (removed in tv-foundation 1.0.0).
- Every screen with initial D-pad focus must explicitly `requestFocus()` — nothing gets focus by default, and an unfocusable destination leaves the nav rail's own item focused, which keeps `ModalNavigationDrawer` open forever (confirmed live in Milestone 2).
- Any `LazyColumn` that gives initial focus to a button inside its first item must also apply the scroll-pin-while-focused defensive pattern from `HomeScreen.kt` (see Task 5) — Compose's own delayed "scroll the focused node into view" is not proven to be scoped only to cold app launch.
- All new leading padding on Title Detail's sections uses `NavRailContentInset` (`ui/nav/Destinations.kt`, currently `96.dp`) — never a bare `48.dp` or other literal, or content renders behind the collapsed nav rail.
- Colors only from `ui/theme/Color.kt` (`Night`, `Night2`, `Night3`, `Bone`, `Ash`, `AshDim`, `Brass`, `BrassHot`) — never a literal hex or `Color.*` constant in a screen/component file.
- New focusable cards follow the exact visual pattern already in `ui/home/components/PosterCard.kt`/`ContinueCard.kt`: `MutableInteractionSource` + `collectIsFocusedAsState()` + `animateFloatAsState(if (focused) 1.08f else 1f)` scale + a 2.dp border that is `Brass` when focused, `Night3` otherwise.
- `ApiService` is a plain interface with no default implementations — every test double implementing it (there is exactly one today, `HomeViewModelTest.kt`'s private `FakeApiService`) must override every method, so adding a method to `ApiService` breaks that file's compilation until it's updated. Task 2 does both in the same task.

---

### Task 1: Title Detail data models

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/data/model/TitleDetailModels.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/data/model/TitleDetailModelsTest.kt`

**Interfaces:**
- Produces: `SeasonSummary(id, number, name, episodes: List<EpisodeSummary>)`, `EpisodeSummary(id, number, name, synopsis, stillUrl?, durationSec?, progressSec?, playable)`, `CreditSummary(personId, tmdbId, name, role, profileUrl?, kind)`, `Resume(kind, id, positionSec, label)`, `TitleDetail(id, type, slug, name, year?, rating?, durationSec?, posterUrl?, backdropUrl?, logoUrl?, synopsis, genres, isPublished, trailerYoutubeId?, streamPath?, seasons, inWatchlist, resume?, cast, crew)`, `Paginated<T>(items: List<T>, page, perPage, total, totalPages)`, `WatchlistRequest(titleId)` — all `@Serializable`, all consumed by Task 2 (`ApiService`) and Task 3 (`TitleDetailViewModel`).

- [ ] **Step 1: Write the failing test**

```kotlin
package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleDetailModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a movie detail payload`() {
        val payload = """
            {
              "id": "t1", "type": "MOVIE", "slug": "some-movie", "name": "Some Movie",
              "year": 2024, "rating": "PG_13", "durationSec": 7200,
              "posterUrl": "https://img/p.jpg", "backdropUrl": "https://img/b.jpg",
              "logoUrl": null, "synopsis": "A synopsis.",
              "genres": [{"id": "g1", "slug": "drama", "name": "Drama"}],
              "isPublished": true, "trailerYoutubeId": "abc123", "streamPath": "/movies/t1",
              "seasons": [], "inWatchlist": true,
              "resume": {"kind": "movie", "id": "t1", "positionSec": 300, "label": "Resume"},
              "cast": [{"personId": "p1", "tmdbId": 1, "name": "Actor One", "role": "Hero", "profileUrl": null, "kind": "CAST"}],
              "crew": [{"personId": "p2", "tmdbId": 2, "name": "Director One", "role": "Director", "profileUrl": null, "kind": "CREW"}]
            }
        """.trimIndent()

        val detail = json.decodeFromString<TitleDetail>(payload)

        assertEquals("Some Movie", detail.name)
        assertTrue(detail.seasons.isEmpty())
        assertTrue(detail.inWatchlist)
        assertEquals("movie", detail.resume?.kind)
        assertEquals(300, detail.resume?.positionSec)
        assertEquals("Actor One", detail.cast.first().name)
        assertEquals("Director One", detail.crew.first().name)
    }

    @Test
    fun `parses a series detail payload with seasons and episodes`() {
        val payload = """
            {
              "id": "t2", "type": "SERIES", "slug": "some-series", "name": "Some Series",
              "year": 2022, "rating": null, "durationSec": null,
              "posterUrl": null, "backdropUrl": null, "logoUrl": null,
              "synopsis": "", "genres": [],
              "isPublished": true, "trailerYoutubeId": null, "streamPath": null,
              "seasons": [
                {
                  "id": "s1", "number": 1, "name": "Season 1",
                  "episodes": [
                    {
                      "id": "e1", "number": 1, "name": "Pilot", "synopsis": "The start.",
                      "stillUrl": "https://img/still.jpg", "durationSec": 1500,
                      "progressSec": 750, "playable": true
                    }
                  ]
                }
              ],
              "inWatchlist": false, "resume": null, "cast": [], "crew": []
            }
        """.trimIndent()

        val detail = json.decodeFromString<TitleDetail>(payload)

        assertEquals(1, detail.seasons.size)
        assertEquals("Pilot", detail.seasons.first().episodes.first().name)
        assertEquals(750, detail.seasons.first().episodes.first().progressSec)
        assertNull(detail.resume)
    }

    @Test
    fun `parses a paginated browse response`() {
        val payload = """
            {
              "items": [
                {
                  "id": "t3", "type": "MOVIE", "slug": "another", "name": "Another",
                  "year": null, "rating": null, "durationSec": null,
                  "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                  "synopsis": "", "genres": []
                }
              ],
              "page": 1, "perPage": 12, "total": 1, "totalPages": 1
            }
        """.trimIndent()

        val page = json.decodeFromString<Paginated<TitleCard>>(payload)

        assertEquals(1, page.items.size)
        assertEquals("Another", page.items.first().name)
        assertEquals(1, page.total)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.data.model.TitleDetailModelsTest"`
Expected: FAIL — `TitleDetail`, `Paginated` etc. are unresolved references (the model file doesn't exist yet).

- [ ] **Step 3: Write the models**

```kotlin
package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors packages/shared/src/catalog.ts's TitleDetail and tmdb.ts's CreditSummary —
 * the fuller payload behind GET /catalog/titles/{slug}, distinct from the lighter
 * TitleCard used in rails (see CatalogModels.kt).
 */
@Serializable
data class SeasonSummary(
    val id: String,
    val number: Int,
    val name: String,
    val episodes: List<EpisodeSummary> = emptyList(),
)

@Serializable
data class EpisodeSummary(
    val id: String,
    val number: Int,
    val name: String,
    val synopsis: String = "",
    val stillUrl: String? = null,
    val durationSec: Int? = null,
    val progressSec: Int? = null,
    val playable: Boolean = false,
)

@Serializable
data class CreditSummary(
    val personId: String,
    val tmdbId: Int,
    val name: String,
    val role: String,
    val profileUrl: String? = null,
    /** "CAST" or "CREW" — TitleDetail already splits these into separate lists, so
     *  nothing in this app needs to filter by this field itself. */
    val kind: String,
)

@Serializable
data class Resume(
    /** "movie" or "episode" — which playable this resolves to. */
    val kind: String,
    val id: String,
    val positionSec: Int,
    val label: String,
)

@Serializable
data class TitleDetail(
    val id: String,
    val type: String,
    val slug: String,
    val name: String,
    val year: Int? = null,
    val rating: String? = null,
    val durationSec: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val synopsis: String = "",
    val genres: List<Genre> = emptyList(),
    val isPublished: Boolean = false,
    val trailerYoutubeId: String? = null,
    val streamPath: String? = null,
    val seasons: List<SeasonSummary> = emptyList(),
    val inWatchlist: Boolean = false,
    val resume: Resume? = null,
    val cast: List<CreditSummary> = emptyList(),
    val crew: List<CreditSummary> = emptyList(),
)

@Serializable
data class Paginated<T>(
    val items: List<T>,
    val page: Int,
    val perPage: Int,
    val total: Int,
    val totalPages: Int,
)

@Serializable
data class WatchlistRequest(val titleId: String)
```

- [ ] **Step 4: Run test to verify it passes**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.data.model.TitleDetailModelsTest"`
Expected: PASS, 3 tests green.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/data/model/TitleDetailModels.kt apps/tv/app/src/test/kotlin/com/ott/tv/data/model/TitleDetailModelsTest.kt
git commit -m "feat(tv): add Title Detail data models"
```

---

### Task 2: New API endpoints

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt`
- Modify: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt:24-41` (its `FakeApiService` must override every `ApiService` method)

**Interfaces:**
- Consumes: `TitleDetail`, `Paginated<T>`, `WatchlistRequest` from Task 1.
- Produces: `ApiService.titleDetail(slug: String): TitleDetail`, `ApiService.browseByGenre(genre: String, perPage: Int = 12): Paginated<TitleCard>`, `ApiService.addToWatchlist(body: WatchlistRequest)`, `ApiService.removeFromWatchlist(titleId: String)` — all consumed by Task 3's `TitleDetailViewModel`.

There is no dedicated test for `ApiService` itself (it's a bare Retrofit interface — the existing file has none either); this task's test coverage is "the module still compiles," verified in Step 3.

- [ ] **Step 1: Add the new endpoints**

Edit `apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt` — add these imports alongside the existing ones:

```kotlin
import com.ott.tv.data.model.Paginated
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import retrofit2.http.DELETE
import retrofit2.http.Query
```

(`TitleCard` is not imported in the current file — `HomeResponse` is the only model referenced today that transitively contains it. All five imports above are new.)

Add these methods inside the `ApiService` interface, after `home()`:

```kotlin
    @GET("catalog/titles/{slug}")
    suspend fun titleDetail(@Path("slug") slug: String): TitleDetail

    @GET("catalog/titles")
    suspend fun browseByGenre(
        @Query("genre") genre: String,
        @Query("perPage") perPage: Int = 12,
    ): Paginated<TitleCard>

    @POST("watchlist")
    suspend fun addToWatchlist(@Body body: WatchlistRequest)

    @DELETE("watchlist/{titleId}")
    suspend fun removeFromWatchlist(@Path("titleId") titleId: String)
```

- [ ] **Step 2: Fix the now-broken `FakeApiService` in `HomeViewModelTest.kt`**

`FakeApiService` (lines 24-41) implements `ApiService` and overrides every method — the four new ones are missing, so the whole test file fails to compile. Add these overrides alongside the existing `TODO("unused")` ones:

```kotlin
    override suspend fun titleDetail(slug: String): TitleDetail = TODO("unused")
    override suspend fun browseByGenre(genre: String, perPage: Int) = TODO("unused")
    override suspend fun addToWatchlist(body: WatchlistRequest) = TODO("unused")
    override suspend fun removeFromWatchlist(titleId: String) = TODO("unused")
```

Add the corresponding imports to `HomeViewModelTest.kt`:

```kotlin
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
```

- [ ] **Step 3: Run the full test suite to verify it compiles and stays green**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL — all existing `HomeViewModelTest` and `TitleDetailModelsTest` tests still pass; no compile errors.

- [ ] **Step 4: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt apps/tv/app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt
git commit -m "feat(tv): add title detail, browse, and watchlist endpoints"
```

---

### Task 3: `TitleDetailViewModel`

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModel.kt`
- Test: `apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt`

**Interfaces:**
- Consumes: `ApiService.titleDetail/browseByGenre/addToWatchlist/removeFromWatchlist` (Task 2), `TitleDetail`, `WatchlistRequest`, `Paginated` (Task 1), `safeCall`/`ApiException` (`data/api/SafeCall.kt`, `ApiException.kt` — already exist, used exactly as `HomeViewModel` uses them).
- Produces: `sealed interface TitleDetailUiState { Loading, Loaded(detail: TitleDetail, moreLikeThis: List<TitleCard>), Error(message: String) }`, `TitleDetailViewModel(api: ApiService, json: Json, savedStateHandle: SavedStateHandle)` with `val uiState: StateFlow<TitleDetailUiState>`, `fun load()`, `fun toggleWatchlist()` — all consumed by Task 5's `TitleDetailScreen`.

- [ ] **Step 1: Write the failing tests**

```kotlin
package com.ott.tv.ui.titledetail

import androidx.lifecycle.SavedStateHandle
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.Genre
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.Paginated
import com.ott.tv.data.model.Profile
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.Resume
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import com.ott.tv.util.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var detailResult: () -> TitleDetail,
    var browseResult: () -> Paginated<TitleCard> = { Paginated(emptyList(), 1, 12, 0, 0) },
    var watchlistShouldFail: Boolean = false,
) : ApiService {
    var addedTitleIds = mutableListOf<String>()
    var removedTitleIds = mutableListOf<String>()

    override suspend fun titleDetail(slug: String): TitleDetail = detailResult()
    override suspend fun browseByGenre(genre: String, perPage: Int) = browseResult()
    override suspend fun addToWatchlist(body: WatchlistRequest) {
        if (watchlistShouldFail) throw IOException("boom")
        addedTitleIds.add(body.titleId)
    }
    override suspend fun removeFromWatchlist(titleId: String) {
        if (watchlistShouldFail) throw IOException("boom")
        removedTitleIds.add(titleId)
    }

    override suspend fun home(): HomeResponse = TODO("unused")
    override suspend fun startDevicePairing(): DeviceStartResponse = TODO("unused")
    override suspend fun pollDevicePairing(body: DevicePollRequest): DevicePollResponse = TODO("unused")
    override suspend fun refresh(body: RefreshRequest): AuthResponse = TODO("unused")
    override suspend fun logout(body: RefreshRequest) = TODO("unused")
    override suspend fun me(): AuthUser = TODO("unused")
    override suspend fun profiles(): List<Profile> = TODO("unused")
    override suspend fun selectProfile(id: String): AuthResponse = TODO("unused")
}

class TitleDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun detail(
        id: String = "t1",
        genres: List<Genre> = listOf(Genre("g1", "drama", "Drama")),
        resume: Resume? = Resume("movie", "t1", 0, "Play"),
        inWatchlist: Boolean = false,
    ) = TitleDetail(id = id, type = "MOVIE", slug = "s", name = "Some Movie", genres = genres, resume = resume, inWatchlist = inWatchlist)

    private fun savedStateHandle(slug: String = "s") = SavedStateHandle(mapOf("slug" to slug))

    @Test
    fun `loads detail and more-like-this, excluding self and capping at 8`() = runTest {
        val self = detail(id = "t1")
        val others = (2..10).map { TitleCard(id = "t$it", type = "MOVIE", slug = "s$it", name = "Title $it") }
        val api = FakeApiService(
            detailResult = { self },
            browseResult = { Paginated(listOf(self.let { TitleCard(it.id, it.type, it.slug, it.name) }) + others, 1, 12, others.size + 1, 1) },
        )
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertEquals("Some Movie", state.detail.name)
        assertEquals(8, state.moreLikeThis.size)
        assertTrue(state.moreLikeThis.none { it.id == "t1" })
    }

    @Test
    fun `has no more-like-this when the title has no genres`() = runTest {
        val api = FakeApiService(detailResult = { detail(genres = emptyList()) })
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertTrue(state.moreLikeThis.isEmpty())
    }

    @Test
    fun `surfaces a detail fetch failure as Error`() = runTest {
        val api = FakeApiService(detailResult = { throw IOException("boom") })
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is TitleDetailUiState.Error)
    }

    @Test
    fun `a more-like-this failure still loads the detail`() = runTest {
        val api = FakeApiService(
            detailResult = { detail() },
            browseResult = { throw IOException("boom") },
        )
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertTrue(state.moreLikeThis.isEmpty())
    }

    @Test
    fun `toggling watchlist optimistically flips state then persists`() = runTest {
        val api = FakeApiService(detailResult = { detail(inWatchlist = false) })
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        viewModel.toggleWatchlist()
        assertTrue((viewModel.uiState.value as TitleDetailUiState.Loaded).detail.inWatchlist)

        advanceUntilIdle()
        assertEquals(listOf("t1"), api.addedTitleIds)
    }

    @Test
    fun `a failed watchlist toggle rolls back`() = runTest {
        val api = FakeApiService(detailResult = { detail(inWatchlist = false) }, watchlistShouldFail = true)
        val viewModel = TitleDetailViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        viewModel.toggleWatchlist()
        advanceUntilIdle()

        assertFalse((viewModel.uiState.value as TitleDetailUiState.Loaded).detail.inWatchlist)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.titledetail.TitleDetailViewModelTest"`
Expected: FAIL to compile — `TitleDetailViewModel`/`TitleDetailUiState` don't exist yet.

- [ ] **Step 3: Write the ViewModel**

```kotlin
package com.ott.tv.ui.titledetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface TitleDetailUiState {
    data object Loading : TitleDetailUiState
    data class Loaded(val detail: TitleDetail, val moreLikeThis: List<TitleCard>) : TitleDetailUiState
    data class Error(val message: String) : TitleDetailUiState
}

@HiltViewModel
class TitleDetailViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val slug: String = savedStateHandle.get<String>("slug").orEmpty()

    private val _uiState = MutableStateFlow<TitleDetailUiState>(TitleDetailUiState.Loading)
    val uiState: StateFlow<TitleDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = TitleDetailUiState.Loading
            _uiState.value = try {
                val detail = safeCall(json) { api.titleDetail(slug) }
                TitleDetailUiState.Loaded(detail = detail, moreLikeThis = fetchMoreLikeThis(detail))
            } catch (e: ApiException) {
                TitleDetailUiState.Error(e.message ?: "Couldn't load this title.")
            } catch (_: Exception) {
                TitleDetailUiState.Error("Couldn't load this title.")
            }
        }
    }

    // A failure here should not sink the whole screen — the hero, cast, crew and
    // episodes are all still perfectly showable without a "more like this" rail.
    private suspend fun fetchMoreLikeThis(detail: TitleDetail): List<TitleCard> {
        val genre = detail.genres.firstOrNull() ?: return emptyList()
        return try {
            safeCall(json) { api.browseByGenre(genre.slug) }
                .items
                .filter { it.id != detail.id }
                .take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun toggleWatchlist() {
        val current = _uiState.value as? TitleDetailUiState.Loaded ?: return
        val addingToWatchlist = !current.detail.inWatchlist
        _uiState.value = current.copy(detail = current.detail.copy(inWatchlist = addingToWatchlist))

        viewModelScope.launch {
            try {
                if (addingToWatchlist) {
                    safeCall(json) { api.addToWatchlist(WatchlistRequest(current.detail.id)) }
                } else {
                    safeCall(json) { api.removeFromWatchlist(current.detail.id) }
                }
            } catch (_: Exception) {
                _uiState.value = current
            }
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests "com.ott.tv.ui.titledetail.TitleDetailViewModelTest"`
Expected: PASS, 6 tests green.

- [ ] **Step 5: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModel.kt apps/tv/app/src/test/kotlin/com/ott/tv/ui/titledetail/TitleDetailViewModelTest.kt
git commit -m "feat(tv): add TitleDetailViewModel"
```

---

### Task 4: Presentational components (hero, skeleton, episode card, person card, season selector)

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/TitleDetailHero.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/TitleDetailSkeleton.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/EpisodeCard.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/PersonCard.kt`
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/SeasonSelector.kt`

**Interfaces:**
- Consumes: `TitleDetail`, `SeasonSummary`, `EpisodeSummary`, `CreditSummary` (Task 1); `NavRailContentInset` (`ui/nav/Destinations.kt`); theme colors (`ui/theme/Color.kt`).
- Produces:
  - `TitleDetailHero(detail, onPlay, onToggleWatchlist, modifier, playFocusRequester: FocusRequester, watchlistFocusRequester: FocusRequester, onPlayFocusChanged: (Boolean) -> Unit = {}, onWatchlistFocusChanged: (Boolean) -> Unit = {})`
  - `TitleDetailSkeleton(modifier: Modifier = Modifier)`
  - `EpisodeCard(episode: EpisodeSummary, onClick: () -> Unit, modifier: Modifier = Modifier)`
  - `PersonCard(credit: CreditSummary, modifier: Modifier = Modifier)`
  - `SeasonSelector(seasons: List<SeasonSummary>, selectedSeasonId: String, onSeasonSelected: (String) -> Unit, modifier: Modifier = Modifier)`

  All five consumed by Task 5's `TitleDetailScreen`. No unit tests — pure presentational Compose, same as `PosterCard`/`ContinueCard`/`HomeSkeleton` in Milestone 2, which also have none; verified visually once assembled (Task 5) and on-device (Task 8).

Note on `PersonCard`: it is deliberately **not** wrapped in anything focusable — cast/crew are display-only (no person-detail screen exists). This means a cast/crew `LazyRow` has nothing for D-pad focus to land on, so pressing down past the episodes rail skips straight over an empty cast/crew section to whatever rail comes next. That is the intended behavior, not a bug to fix in a later task.

- [ ] **Step 1: Write `TitleDetailHero.kt`**

```kotlin
package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/**
 * Detail's own hero — distinct from Home's HeroSection because the facts row and
 * button set differ (season count instead of duration for series; a Watchlist
 * toggle instead of "More info", since we're already on the info screen). Reuses
 * the same heightIn(min)/matchParentSize/NavRailContentInset fixes verbatim.
 */
@Composable
fun TitleDetailHero(
    detail: TitleDetail,
    onPlay: () -> Unit,
    onToggleWatchlist: () -> Unit,
    modifier: Modifier = Modifier,
    playFocusRequester: FocusRequester,
    watchlistFocusRequester: FocusRequester,
    onPlayFocusChanged: (Boolean) -> Unit = {},
    onWatchlistFocusChanged: (Boolean) -> Unit = {},
) {
    val facts = listOfNotNull(
        detail.rating?.replace('_', '-'),
        detail.year?.toString(),
        if (detail.type == "SERIES") {
            detail.seasons.size.takeIf { it > 0 }?.let { count -> "$count season${if (count != 1) "s" else ""}" }
        } else {
            detail.durationSec?.let { "${it / 60} min" }
        },
        detail.genres.take(2).joinToString(" · ") { it.name }.takeIf { it.isNotBlank() },
    )

    Box(modifier = modifier.fillMaxWidth().heightIn(min = 360.dp).background(Night3)) {
        AsyncImage(
            model = detail.backdropUrl ?: detail.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.horizontalGradient(listOf(Night, Night.copy(alpha = 0.1f)))),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = NavRailContentInset, bottom = 28.dp)
                .width(520.dp),
        ) {
            if (detail.logoUrl != null) {
                AsyncImage(
                    model = detail.logoUrl,
                    contentDescription = detail.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier.height(72.dp),
                )
            } else {
                Text(
                    text = detail.name,
                    color = Bone,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (facts.isNotEmpty()) {
                Text(text = facts.joinToString("  ·  "), color = Ash, fontSize = 13.sp)
            }
            if (detail.synopsis.isNotBlank()) {
                Text(
                    text = detail.synopsis,
                    color = Ash,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (detail.resume != null) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier
                            .focusRequester(playFocusRequester)
                            .onFocusChanged { onPlayFocusChanged(it.isFocused) },
                    ) { Text(text = "Play") }
                }
                Button(
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .focusRequester(watchlistFocusRequester)
                        .onFocusChanged { onWatchlistFocusChanged(it.isFocused) },
                ) { Text(text = if (detail.inWatchlist) "✓ In List" else "+ Watchlist") }
            }
        }
    }
}
```

- [ ] **Step 2: Write `TitleDetailSkeleton.kt`**

```kotlin
package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Night3

/** Flat blocks shaped like the real hero + one rail — same approach as HomeSkeleton. */
@Composable
fun TitleDetailSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(360.dp).background(Night3))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .padding(start = NavRailContentInset)
                    .width(160.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Night3),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = NavRailContentInset),
            ) {
                repeat(4) {
                    Box(
                        modifier = Modifier
                            .width(280.dp)
                            .height(158.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Night3),
                    )
                }
            }
        }
    }
}
```

- [ ] **Step 3: Write `EpisodeCard.kt`**

```kotlin
package com.ott.tv.ui.titledetail.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.EpisodeSummary
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.AshDim
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val CardWidth = 280.dp

@Composable
fun EpisodeCard(episode: EpisodeSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "episodeScale")
    val durationSec = episode.durationSec
    val progressSec = episode.progressSec
    val fraction = if (durationSec != null && durationSec > 0 && progressSec != null) {
        (progressSec.toFloat() / durationSec).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(modifier = modifier.width(CardWidth).scale(scale)) {
        Surface(
            onClick = onClick,
            enabled = episode.playable,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(4.dp))
                .border(2.dp, if (focused) Brass else Night3, RoundedCornerShape(4.dp)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = episode.stillUrl,
                    contentDescription = episode.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(Night3),
                )
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .background(Brass),
                    )
                }
            }
        }
        Text(
            text = "${episode.number}. ${episode.name}",
            color = if (focused) Bone else Ash,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        episode.durationSec?.let { seconds ->
            Text(text = "${seconds / 60} min", color = AshDim, fontSize = 11.sp)
        }
    }
}
```

- [ ] **Step 4: Write `PersonCard.kt`**

```kotlin
package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.CreditSummary
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night3

private val CardWidth = 110.dp

/** Display-only — there is no person-detail screen to navigate to, so this is a
 *  plain (non-focusable, non-clickable) composable, unlike every other card in
 *  this app's rails. */
@Composable
fun PersonCard(credit: CreditSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier.width(CardWidth)) {
        AsyncImage(
            model = credit.profileUrl,
            contentDescription = credit.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(percent = 50))
                .background(Night3),
        )
        Text(
            text = credit.name,
            color = Bone,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(text = credit.role, color = Ash, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
```

- [ ] **Step 5: Write `SeasonSelector.kt`**

```kotlin
package com.ott.tv.ui.titledetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.data.model.SeasonSummary
import com.ott.tv.ui.nav.NavRailContentInset
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/** Plain clickable() chips, not Surface — Surface's exact color-override API isn't
 *  needed here since focus/selected color is driven manually either way, and
 *  clickable() already gets D-pad focus and Enter-to-select for free. */
@Composable
fun SeasonSelector(
    seasons: List<SeasonSummary>,
    selectedSeasonId: String,
    onSeasonSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
        modifier = modifier,
    ) {
        items(seasons, key = { it.id }) { season ->
            val selected = season.id == selectedSeasonId
            val interactionSource = remember { MutableInteractionSource() }
            val focused by interactionSource.collectIsFocusedAsState()

            Text(
                text = "Season ${season.number}",
                color = if (selected) Night else Bone,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) Brass else Night3)
                    .border(2.dp, if (focused) BrassHot else Color.Transparent, RoundedCornerShape(20.dp))
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onSeasonSelected(season.id)
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
```

- [ ] **Step 6: Compile-check (no automated test — pure presentational components)**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/components/
git commit -m "feat(tv): add Title Detail presentational components"
```

---

### Task 5: `TitleDetailScreen`

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt`

**Interfaces:**
- Consumes: `TitleDetailViewModel`/`TitleDetailUiState` (Task 3); `TitleDetailHero`, `TitleDetailSkeleton`, `EpisodeCard`, `PersonCard`, `SeasonSelector` (Task 4); `PosterCard` (`ui/home/components/PosterCard.kt`, existing, reused verbatim for more-like-this); `NavRailContentInset` (`ui/nav/Destinations.kt`).
- Produces: `TitleDetailScreen(onWatch: (kind: String, id: String) -> Unit, onTitleClick: (String) -> Unit, viewModel: TitleDetailViewModel = hiltViewModel())` — consumed by Task 7's `MainScaffold` wiring.

No new automated test — this composable only assembles already-tested/already-visual pieces; verified on-device in Task 8, same as `HomeScreen` was in Milestone 2.

- [ ] **Step 1: Write `TitleDetailScreen.kt`**

```kotlin
package com.ott.tv.ui.titledetail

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
import androidx.tv.material3.Button
import androidx.tv.material3.Text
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

@Composable
fun TitleDetailScreen(
    onWatch: (kind: String, id: String) -> Unit,
    onTitleClick: (String) -> Unit,
    viewModel: TitleDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val playFocusRequester = remember { FocusRequester() }
    val watchlistFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val loadedDetail = (state as? TitleDetailUiState.Loaded)?.detail
    LaunchedEffect(loadedDetail != null) {
        if (loadedDetail != null) {
            runCatching {
                if (loadedDetail.resume != null) playFocusRequester.requestFocus() else watchlistFocusRequester.requestFocus()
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

            is TitleDetailUiState.Error -> TitleDetailError(message = current.message, onRetry = viewModel::load)

            is TitleDetailUiState.Loaded -> {
                var selectedSeasonId by remember(current.detail.id) {
                    mutableStateOf(current.detail.seasons.firstOrNull()?.id.orEmpty())
                }
                val selectedSeason = current.detail.seasons.firstOrNull { it.id == selectedSeasonId }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    item(key = "hero") {
                        TitleDetailHero(
                            detail = current.detail,
                            onPlay = { current.detail.resume?.let { onWatch(it.kind, it.id) } },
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
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
                            ) {
                                items(selectedSeason?.episodes.orEmpty(), key = { it.id }) { episode ->
                                    EpisodeCard(episode = episode, onClick = { onWatch("episode", episode.id) })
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
                                    items(current.moreLikeThis, key = { it.id }) { title ->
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
private fun CreditRail(heading: String, credits: List<com.ott.tv.data.model.CreditSummary>) {
    Column {
        SectionHeading(text = heading)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(start = NavRailContentInset, end = 48.dp),
        ) {
            items(credits, key = { it.personId }) { credit -> PersonCard(credit = credit) }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        color = Bone,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = NavRailContentInset, bottom = 10.dp),
    )
}

/** Same focused-retry pattern as HomeScreen's private HomeError. */
@Composable
private fun TitleDetailError(message: String, onRetry: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Couldn't load this title", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = Ash, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        Button(onClick = onRetry, modifier = Modifier.focusRequester(focusRequester)) {
            Text(text = "Try again")
        }
    }
}
```

- [ ] **Step 2: Compile-check**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/titledetail/TitleDetailScreen.kt
git commit -m "feat(tv): assemble TitleDetailScreen"
```

---

### Task 6: `PlayerStub`

**Files:**
- Create: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerStubScreen.kt`

**Interfaces:**
- Produces: `PlayerStubScreen(kind: String, id: String)` — consumed by Task 7's `MainScaffold` wiring at the new `watch/{kind}/{id}` route.

- [ ] **Step 1: Write `PlayerStubScreen.kt`**

```kotlin
package com.ott.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

/**
 * Proves the resume-resolution and navigation logic (Home hero, Title Detail,
 * episode cards) end to end without building real playback — that is Player's
 * own future milestone (Media3 is already a dependency, still unused).
 *
 * Explicitly focusable and self-focusing on arrival, same reason as StubScreen:
 * with nothing focusable here, a D-pad press has nowhere to go and the nav rail
 * (or, from Title Detail, that screen's own focus) never releases.
 */
@Composable
fun PlayerStubScreen(kind: String, id: String) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .padding(48.dp)
            .focusRequester(focusRequester)
            .focusable(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Would play $kind $id", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = "Player is a future milestone", color = Ash, fontSize = 14.sp)
    }
}
```

- [ ] **Step 2: Compile-check**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:compileDebugKotlin`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/player/PlayerStubScreen.kt
git commit -m "feat(tv): add PlayerStub"
```

---

### Task 7: Wire it all into navigation

**Files:**
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt:138-167`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`
- Modify: `apps/tv/app/src/main/kotlin/com/ott/tv/ui/stubs/StubScreen.kt` (remove now-dead `TitleStubScreen`)

**Interfaces:**
- Consumes: `TitleDetailScreen` (Task 5), `PlayerStubScreen` (Task 6).
- Produces: `WATCH_ROUTE` constant + `watchRoute(kind: String, id: String): String` helper in `Destinations.kt`, consumed by `MainScaffold`'s `AppNavHost`.

- [ ] **Step 1: Add the watch route to `Destinations.kt`**

Add below the existing `TITLE_ROUTE`/`titleRoute()`:

```kotlin
/** What to play; PlayerStub until the real Player milestone. */
const val WATCH_ROUTE = "watch/{kind}/{id}"

fun watchRoute(kind: String, id: String): String = "watch/$kind/$id"
```

- [ ] **Step 2: Wire the routes in `MainScaffold.kt`**

Replace the `TITLE_ROUTE` composable block (currently rendering `TitleStubScreen`) and add the new watch route. Replace this:

```kotlin
        composable(
            route = TITLE_ROUTE,
            arguments = listOf(navArgument("slug") { type = NavType.StringType }),
        ) { entry ->
            TitleStubScreen(slug = entry.arguments?.getString("slug").orEmpty())
        }
```

with:

```kotlin
        composable(
            route = TITLE_ROUTE,
            arguments = listOf(navArgument("slug") { type = NavType.StringType }),
        ) {
            TitleDetailScreen(
                onWatch = { kind, id -> navController.navigate(watchRoute(kind, id)) },
                onTitleClick = { slug -> navController.navigate(titleRoute(slug)) },
            )
        }
        composable(
            route = WATCH_ROUTE,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("id") { type = NavType.StringType },
            ),
        ) { entry ->
            PlayerStubScreen(
                kind = entry.arguments?.getString("kind").orEmpty(),
                id = entry.arguments?.getString("id").orEmpty(),
            )
        }
```

Update the `HomeScreen` call one composable up in the same file — it now needs an `onWatch` callback (Step 3 adds the parameter):

```kotlin
        composable(Destination.Home.route) {
            HomeScreen(
                onTitleClick = { slug -> navController.navigate(titleRoute(slug)) },
                onWatch = { kind, id -> navController.navigate(watchRoute(kind, id)) },
            )
        }
```

Remove the now-unused `import com.ott.tv.ui.stubs.TitleStubScreen` and add `import com.ott.tv.ui.player.PlayerStubScreen` and `import com.ott.tv.ui.titledetail.TitleDetailScreen`.

- [ ] **Step 3: Branch Home's hero Play button by title type**

Edit `HomeScreen.kt` — add an `onWatch` parameter and change the hero's `onPlay` to route by `billboard.type` instead of always calling `onTitleClick`:

```kotlin
@Composable
fun HomeScreen(
    onTitleClick: (String) -> Unit,
    onWatch: (kind: String, id: String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
```

And in the `HeroSection(...)` call:

```kotlin
                            HeroSection(
                                title = billboard,
                                onPlay = {
                                    // Matches the web hero exactly: a movie has everything it
                                    // needs to play right here; a series needs the full detail
                                    // response to know which episode to resume, so it goes to
                                    // Detail instead (same destination as "More info").
                                    if (billboard.type == "MOVIE") {
                                        onWatch("movie", billboard.id)
                                    } else {
                                        onTitleClick(billboard.slug)
                                    }
                                },
                                onMoreInfo = { onTitleClick(billboard.slug) },
                                playFocusRequester = heroFocusRequester,
                                onPlayFocusChanged = { isPlayFocused = it },
                            )
```

- [ ] **Step 4: Remove the now-dead `TitleStubScreen`**

In `StubScreen.kt`, delete this function (nothing calls it anymore — `MainScaffold` now uses `TitleDetailScreen` directly):

```kotlin
@Composable
fun TitleStubScreen(slug: String) = StubScreen(title = slug)
```

- [ ] **Step 5: Run the full test suite**

Run: `cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest`
Expected: BUILD SUCCESSFUL, all tests green.

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt apps/tv/app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt apps/tv/app/src/main/kotlin/com/ott/tv/ui/stubs/StubScreen.kt
git commit -m "feat(tv): wire Title Detail and PlayerStub into navigation"
```

---

### Task 8: Build, install, and verify on-device

**Files:** none (verification only).

- [ ] **Step 1: Build and install the debug APK**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- [ ] **Step 2: Verify on the device**

Launch the app (force-stop + relaunch if it was already running, so the new APK's code is actually what's on screen), reach Home, and manually confirm, taking screenshots at each step:

- A poster/continue/channel card opens Title Detail (not the old "Coming soon" stub) — hero renders with backdrop, name/logo, facts, synopsis, Play (if resumable) and Watchlist toggle.
- For a series title: a season selector appears with episode cards beneath it; switching seasons swaps the episode row; clicking an episode opens `PlayerStub` showing `episode <id>`.
- For a movie title with nothing resumable (`resume == null`): no Play button renders, only Watchlist toggle, and it receives initial focus instead.
- Cast/Crew rails render when present, are visually correct, and are confirmed non-interactive (D-pad down/up skips over them to the next real rail).
- "More like this" renders poster cards; clicking one opens that title's own Detail screen, and Back from there returns to the previous title's Detail (not Home).
- Watchlist toggle flips the button's icon/label immediately on click.
- From Home: the hero's Play button on a **movie** billboard opens `PlayerStub` directly; on a **series** billboard, it opens Title Detail instead (same as "More info").
- Pressing Left to open the nav rail from anywhere on Title Detail, then Right, closes it correctly and returns focus to Detail's content — this exercises the exact same drawer-close mechanism fixed for Home, on a new screen.
- Loading and error states: confirm `TitleDetailSkeleton` appears briefly on a fresh navigation, and stopping the API server mid-load shows the focused-retry error screen.

- [ ] **Step 3: Fix any issues found live**

If any of the above surfaces a real bug (matching this session's established pattern — several Home bugs were only found this way), fix it, rebuild, reinstall, and re-verify before moving on. Do not consider this task done from code review alone.

- [ ] **Step 4: Final commit**

If Step 3 required fixes, commit them now with a message describing what was found and fixed (matching the style of this project's prior on-device-bug-fix commits — e.g. `6d5253f`, `cc96b87`).

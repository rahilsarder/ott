# Android TV Home Screen and Navigation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the Android TV Home screen and the navigation shell around it, so selecting a profile lands on a real, browsable Home instead of a dead end.

**Architecture:** A four-way session gate chooses between Loading / Pairing / ProfilePicker / MainScaffold. `MainScaffold` wraps a `ModalNavigationDrawer` (left rail, expands on focus, overlays content) around a `NavHost`. Home is the only real destination; Live, Movies, Series, Search and Title Detail are navigable stubs. Home renders from a single `GET /home` call.

**Tech Stack:** Kotlin, Compose for TV (`androidx.tv:tv-material:1.0.0`, `tv-foundation:1.0.0`), Navigation Compose 2.8.0, Hilt, Retrofit + kotlinx.serialization, Coil. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-09-13-tv-home-and-navigation-design.md`

## Global Constraints

- Module root is `apps/tv`. All Gradle commands run from there.
- Builds require JDK 17: `export JAVA_HOME="$(brew --prefix openjdk@17)"` before `./gradlew`.
- Package root is `com.ott.tv`; sources live under `app/src/main/kotlin/com/ott/tv/`.
- Colours come from `ui/theme/Color.kt` only — `Night`, `Night2`, `Night3`, `Hairline`, `Brass`, `BrassHot`, `Bone`, `Ash`, `AshDim`. Never hardcode hex in UI code.
- ViewModels inject `ApiService` and `Json` directly and call `safeCall(json) { }`, matching `ProfilePickerViewModel`. There is no repository layer for screen-local data.
- `Json` is configured with `ignoreUnknownKeys = true`, so models may declare a subset of API fields.
- Every model field that the API can omit or null must have a Kotlin default.
- UI state is a `sealed interface` with `Loading` / `Loaded` / `Error`, matching `ProfilePickerUiState`.
- On-device verification uses the connected Mi Box: `./gradlew installDebug`, then `adb shell monkey -p com.ott.tv -c android.intent.category.LAUNCHER 1`. `adb` lives at `~/Library/Android/sdk/platform-tools/adb`.

---

### Task 1: Catalog models and the `/home` endpoint

**Files:**
- Create: `app/src/main/kotlin/com/ott/tv/data/model/CatalogModels.kt`
- Modify: `app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt`
- Test: `app/src/test/kotlin/com/ott/tv/data/model/CatalogModelsTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces: `HomeResponse(billboard: TitleCard?, rails: List<Rail>)`, `Rail(kind, id, title, meta, href, titles, continueItems, channels)`, `TitleCard(id, type, slug, name, year, rating, durationSec, posterUrl, backdropUrl, logoUrl, synopsis, genres)`, `Genre(id, slug, name)`, `ContinueItem(kind, id, title, label, positionSec, durationSec, percent)`, `Channel(id, slug, name, description, category, logoUrl, hasDvr, sortOrder, now, next)`, `Programme(id, title, description, startsAt, endsAt)`, and `ApiService.home(): HomeResponse`.

- [ ] **Step 1: Write the failing test**

Create `app/src/test/kotlin/com/ott/tv/data/model/CatalogModelsTest.kt`:

```kotlin
package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a home payload with all three rail shapes`() {
        val payload = """
            {
              "billboard": {
                "id": "t1", "type": "MOVIE", "slug": "some-movie", "name": "Some Movie",
                "year": 2024, "rating": "PG_13", "durationSec": 7200,
                "posterUrl": "https://img/p.jpg", "backdropUrl": "https://img/b.jpg",
                "logoUrl": null, "synopsis": "A synopsis.",
                "genres": [{"id": "g1", "slug": "drama", "name": "Drama"}]
              },
              "rails": [
                {
                  "kind": "continue", "id": "continue", "title": "Carry on watching",
                  "meta": "2 in progress",
                  "continueItems": [
                    {
                      "kind": "episode", "id": "e1",
                      "title": {
                        "id": "t2", "type": "SERIES", "slug": "some-series", "name": "Some Series",
                        "year": 2022, "rating": null, "durationSec": null,
                        "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                        "synopsis": "", "genres": []
                      },
                      "label": "S1 E2 · Episode 2", "positionSec": 300, "durationSec": 1200, "percent": 25
                    }
                  ]
                },
                {
                  "kind": "trending", "id": "trending", "title": "Trending now",
                  "titles": [
                    {
                      "id": "t3", "type": "MOVIE", "slug": "another", "name": "Another",
                      "year": null, "rating": null, "durationSec": null,
                      "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                      "synopsis": "", "genres": []
                    }
                  ]
                },
                {
                  "kind": "live", "id": "live", "title": "On air",
                  "channels": [
                    {
                      "id": "c1", "slug": "news-24", "name": "News 24", "description": "",
                      "category": "News", "logoUrl": null, "hasDvr": false, "sortOrder": 0,
                      "now": {"id": "p1", "title": "Headlines", "description": "",
                              "startsAt": "2026-09-13T10:00:00.000Z", "endsAt": "2026-09-13T10:30:00.000Z"},
                      "next": null
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val home = json.decodeFromString<HomeResponse>(payload)

        assertEquals("Some Movie", home.billboard?.name)
        assertEquals("Drama", home.billboard?.genres?.first()?.name)
        assertEquals(3, home.rails.size)

        val continueRail = home.rails[0]
        assertEquals("continue", continueRail.kind)
        assertEquals(25, continueRail.continueItems?.first()?.percent)
        assertEquals("Some Series", continueRail.continueItems?.first()?.title?.name)
        assertTrue(continueRail.titles.isNullOrEmpty())

        assertEquals("Another", home.rails[1].titles?.first()?.name)
        assertEquals("News 24", home.rails[2].channels?.first()?.name)
        assertEquals("Headlines", home.rails[2].channels?.first()?.now?.title)
        assertNull(home.rails[2].channels?.first()?.next)
    }

    @Test
    fun `tolerates a null billboard and a rail with no items`() {
        val payload = """
            {"billboard": null, "rails": [{"kind": "genre", "id": "g-drama", "title": "Drama"}]}
        """.trimIndent()

        val home = json.decodeFromString<HomeResponse>(payload)

        assertNull(home.billboard)
        assertEquals("Drama", home.rails.first().title)
        assertNull(home.rails.first().titles)
        assertNull(home.rails.first().meta)
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests '*CatalogModelsTest*'
```

Expected: FAIL — `Unresolved reference: HomeResponse`.

- [ ] **Step 3: Write the models**

Create `app/src/main/kotlin/com/ott/tv/data/model/CatalogModels.kt`:

```kotlin
package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors packages/shared/src/catalog.ts, rails.ts and channel.ts. Only the fields
 * the TV app renders are declared — the Json instance is configured with
 * ignoreUnknownKeys, so the rest of each payload is ignored rather than fatal.
 */
@Serializable
data class Genre(
    val id: String,
    val slug: String,
    val name: String,
)

@Serializable
data class TitleCard(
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
)

@Serializable
data class ContinueItem(
    /** "movie" or "episode" — which playable this resumes. */
    val kind: String,
    val id: String,
    val title: TitleCard,
    val label: String,
    val positionSec: Int,
    val durationSec: Int,
    val percent: Int,
)

@Serializable
data class Programme(
    val id: String,
    val title: String,
    val description: String = "",
    val startsAt: String,
    val endsAt: String,
)

@Serializable
data class Channel(
    val id: String,
    val slug: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    val logoUrl: String? = null,
    val hasDvr: Boolean = false,
    val sortOrder: Int = 0,
    val now: Programme? = null,
    val next: Programme? = null,
)

/**
 * One rail carries exactly one of titles/continueItems/channels, chosen by [kind]
 * ("continue", "trending", "new", "because", "genre", "watchlist", "live").
 */
@Serializable
data class Rail(
    val kind: String,
    val id: String,
    val title: String,
    val meta: String? = null,
    val href: String? = null,
    val titles: List<TitleCard>? = null,
    val continueItems: List<ContinueItem>? = null,
    val channels: List<Channel>? = null,
)

@Serializable
data class HomeResponse(
    val billboard: TitleCard? = null,
    val rails: List<Rail> = emptyList(),
)
```

- [ ] **Step 4: Add the endpoint**

In `app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt`, add the import and the method:

```kotlin
import com.ott.tv.data.model.HomeResponse
```

```kotlin
    @GET("home")
    suspend fun home(): HomeResponse
```

- [ ] **Step 5: Run the test to verify it passes**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests '*CatalogModelsTest*'
```

Expected: PASS, 2 tests.

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/data/model/CatalogModels.kt apps/tv/app/src/main/kotlin/com/ott/tv/data/api/ApiService.kt apps/tv/app/src/test/kotlin/com/ott/tv/data/model/CatalogModelsTest.kt
git commit -m "Add TV catalog models and the /home endpoint"
```

---

### Task 2: HomeViewModel

**Files:**
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/HomeViewModel.kt`
- Create: `app/src/test/kotlin/com/ott/tv/util/MainDispatcherRule.kt`
- Create: `app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `ApiService.home()`, `HomeResponse`, `TitleCard`, `Rail` from Task 1.
- Produces: `HomeUiState` (`Loading`, `Loaded(billboard: TitleCard?, rails: List<Rail>)`, `Error(message: String)`), `HomeViewModel.uiState: StateFlow<HomeUiState>`, `HomeViewModel.load()`.

- [ ] **Step 1: Write the test dispatcher rule**

Create `app/src/test/kotlin/com/ott/tv/util/MainDispatcherRule.kt`:

```kotlin
package com.ott.tv.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * viewModelScope dispatches on Dispatchers.Main, which has no implementation in a
 * plain JVM unit test — without this every ViewModel test fails at construction.
 */
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
```

- [ ] **Step 2: Write the failing test**

Create `app/src/test/kotlin/com/ott/tv/ui/home/HomeViewModelTest.kt`:

```kotlin
package com.ott.tv.ui.home

import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.Profile
import com.ott.tv.data.model.Rail
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.TitleCard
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
    var result: () -> HomeResponse,
) : ApiService {
    var homeCallCount = 0

    override suspend fun home(): HomeResponse {
        homeCallCount++
        return result()
    }

    override suspend fun startDevicePairing(): DeviceStartResponse = TODO("unused")
    override suspend fun pollDevicePairing(body: DevicePollRequest): DevicePollResponse = TODO("unused")
    override suspend fun refresh(body: RefreshRequest): AuthResponse = TODO("unused")
    override suspend fun logout(body: RefreshRequest) = TODO("unused")
    override suspend fun me(): AuthUser = TODO("unused")
    override suspend fun profiles(): List<Profile> = TODO("unused")
    override suspend fun selectProfile(id: String): AuthResponse = TODO("unused")
}

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private val billboard = TitleCard(id = "t1", type = "MOVIE", slug = "s", name = "Some Movie")
    private val rails = listOf(Rail(kind = "trending", id = "trending", title = "Trending now"))

    @Test
    fun `loads the home payload into Loaded`() = runTest {
        val api = FakeApiService { HomeResponse(billboard = billboard, rails = rails) }
        val viewModel = HomeViewModel(api, json)

        advanceUntilIdle()

        // Cast rather than assertTrue(is …) — JUnit assertions do not smart-cast,
        // so the property reads below would not compile behind one.
        val state = viewModel.uiState.value as HomeUiState.Loaded
        assertEquals("Some Movie", state.billboard?.name)
        assertEquals("Trending now", state.rails.first().title)
    }

    @Test
    fun `surfaces a failure as Error`() = runTest {
        val api = FakeApiService { throw IOException("boom") }
        val viewModel = HomeViewModel(api, json)

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is HomeUiState.Error)
    }

    @Test
    fun `load retries after a failure`() = runTest {
        var shouldFail = true
        val api = FakeApiService {
            if (shouldFail) throw IOException("boom") else HomeResponse(billboard = billboard, rails = rails)
        }
        val viewModel = HomeViewModel(api, json)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is HomeUiState.Error)

        shouldFail = false
        viewModel.load()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is HomeUiState.Loaded)
        assertEquals(2, api.homeCallCount)
    }
}
```

- [ ] **Step 3: Run the test to verify it fails**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests '*HomeViewModelTest*'
```

Expected: FAIL — `Unresolved reference: HomeViewModel`.

- [ ] **Step 4: Write the ViewModel**

Create `app/src/main/kotlin/com/ott/tv/ui/home/HomeViewModel.kt`:

```kotlin
package com.ott.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ott.tv.data.api.ApiException
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.Rail
import com.ott.tv.data.model.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Loaded(val billboard: TitleCard?, val rails: List<Rail>) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: ApiService,
    private val json: Json,
) : ViewModel() {

    private val _uiState = MutableStateFlow<HomeUiState>(HomeUiState.Loading)
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = HomeUiState.Loading
            _uiState.value = try {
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
    }
}
```

- [ ] **Step 5: Run the test to verify it passes**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest --tests '*HomeViewModelTest*'
```

Expected: PASS, 3 tests.

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/HomeViewModel.kt apps/tv/app/src/test/kotlin/com/ott/tv/
git commit -m "Add HomeViewModel with loading, error and retry states"
```

---

### Task 3: Navigation shell with stub destinations

**Files:**
- Create: `app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/stubs/StubScreen.kt`
- Modify: `app/src/main/kotlin/com/ott/tv/ui/nav/NavGraph.kt`
- Modify: `app/src/main/kotlin/com/ott/tv/ui/profiles/ProfilePickerScreen.kt`

**Interfaces:**
- Consumes: `SessionState.profile` from `SessionRepository`.
- Produces: `Destination` (route constants), `MainScaffold()`, `StubScreen(title: String)`, `TitleStubScreen(slug: String)`.

- [ ] **Step 1: Define the destinations**

Create `app/src/main/kotlin/com/ott/tv/ui/nav/Destinations.kt`:

```kotlin
package com.ott.tv.ui.nav

/**
 * Mirrors the web app's nav (apps/web/src/projection/shell.tsx). Home is the only
 * real destination this milestone; the rest render StubScreen so nothing in the
 * rail swallows a keypress.
 */
enum class Destination(val route: String, val label: String) {
    Home("home", "Home"),
    Live("live", "Live"),
    Movies("movies", "Movies"),
    Series("series", "Series"),
    Search("search", "Search"),
}

/** Title detail takes a slug; it is a stub until its own milestone. */
const val TITLE_ROUTE = "title/{slug}"

fun titleRoute(slug: String): String = "title/$slug"
```

- [ ] **Step 2: Write the stub screens**

Create `app/src/main/kotlin/com/ott/tv/ui/stubs/StubScreen.kt`:

```kotlin
package com.ott.tv.ui.stubs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

/** Placeholder destination — replaced one-for-one as each screen's milestone lands. */
@Composable
fun StubScreen(title: String) {
    Column(
        modifier = Modifier.fillMaxSize().background(Night).padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = title, color = Bone, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Text(text = "Coming soon", color = Ash, fontSize = 16.sp)
    }
}

@Composable
fun TitleStubScreen(slug: String) = StubScreen(title = slug)
```

- [ ] **Step 3: Write the scaffold**

Create `app/src/main/kotlin/com/ott/tv/ui/nav/MainScaffold.kt`:

```kotlin
package com.ott.tv.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import com.ott.tv.ui.home.HomeScreen
import com.ott.tv.ui.stubs.StubScreen
import com.ott.tv.ui.stubs.TitleStubScreen
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2

/**
 * The signed-in shell: a left rail that expands on focus, overlaying the content
 * rather than reflowing it (see the milestone spec for why), wrapped around the
 * app's NavHost. Home is the start destination, so BACK from any other
 * destination returns here and BACK at Home exits the app.
 */
@Composable
fun MainScaffold() {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(Night2)
                    .padding(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Destination.entries.forEach { destination ->
                    NavigationDrawerItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            if (currentRoute != destination.route) {
                                navController.navigate(destination.route) {
                                    popUpTo(Destination.Home.route)
                                    launchSingleTop = true
                                }
                            }
                        },
                        leadingContent = {
                            Text(text = destination.label.take(1), color = Bone, fontSize = 16.sp)
                        },
                    ) {
                        Text(text = destination.label)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Focusable but inert this milestone — profile switching and sign-out
                // belong to a later settings pass. Present now so the rail's final
                // layout does not shift when they land.
                NavigationDrawerItem(
                    selected = false,
                    onClick = { },
                    leadingContent = { Text(text = "P", color = Ash, fontSize = 16.sp) },
                ) {
                    Text(text = "Profile")
                }
            }
        },
    ) {
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier.fillMaxSize().background(Night),
        ) {
            composable(Destination.Home.route) {
                HomeScreen(onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
            }
            composable(Destination.Live.route) { StubScreen(title = "Live") }
            composable(Destination.Movies.route) { StubScreen(title = "Movies") }
            composable(Destination.Series.route) { StubScreen(title = "Series") }
            composable(Destination.Search.route) { StubScreen(title = "Search") }
            composable(
                route = TITLE_ROUTE,
                arguments = listOf(navArgument("slug") { type = NavType.StringType }),
            ) { entry ->
                TitleStubScreen(slug = entry.arguments?.getString("slug").orEmpty())
            }
        }
    }
}
```

Note: this references `HomeScreen(onTitleClick =)`, which Task 4 creates. Until then the module will not compile — Task 3 and Task 4 are committed together at the end of Task 4. Build verification for Task 3 happens in Task 4's Step 5.

- [ ] **Step 4: Rewrite the gate**

Replace the body of `app/src/main/kotlin/com/ott/tv/ui/nav/NavGraph.kt`:

```kotlin
package com.ott.tv.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Text
import com.ott.tv.ui.pairing.PairingScreen
import com.ott.tv.ui.profiles.ProfilePickerScreen
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

/**
 * Root gate. Selecting a profile needs no navigation call — SessionRepository
 * updates SessionState.profile and this recomposes straight into MainScaffold.
 */
@Composable
fun OttNavGraph(rootViewModel: RootViewModel = hiltViewModel()) {
    val sessionState by rootViewModel.session.state.collectAsState()

    when {
        !sessionState.ready -> LoadingScreen()
        sessionState.user == null -> PairingScreen()
        sessionState.profile == null -> ProfilePickerScreen()
        else -> MainScaffold()
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize().background(Night),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = "Loading…", color = Bone)
    }
}
```

- [ ] **Step 5: Drop the dead callback from ProfilePickerScreen**

In `app/src/main/kotlin/com/ott/tv/ui/profiles/ProfilePickerScreen.kt`, remove the `onProfileSelected` parameter from the signature and its call inside the tile's `onClick`, leaving `viewModel.select(profile)`. Remove the now-unused `com.ott.tv.data.model.Profile` import only if nothing else in the file uses it.

- [ ] **Step 6: Commit**

Deferred — Task 3 and Task 4 land in one commit, because `MainScaffold` references `HomeScreen`.

---

### Task 4: Cards, rails, and the Home screen body

**Files:**
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/PosterCard.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/ContinueCard.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/ChannelCard.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/RailRow.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `HomeUiState`, `HomeViewModel` (Task 2); `TitleCard`, `Rail`, `ContinueItem`, `Channel` (Task 1).
- Produces: `HomeScreen(onTitleClick: (String) -> Unit)`, `RailRow(rail: Rail, onTitleClick: (String) -> Unit, modifier: Modifier)`, `PosterCard`, `ContinueCard`, `ChannelCard`.

- [ ] **Step 1: Write the poster card**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/PosterCard.kt`:

```kotlin
package com.ott.tv.ui.home.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val CardWidth = 150.dp

@Composable
fun PosterCard(title: TitleCard, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "posterScale")

    Column(modifier = modifier.width(CardWidth).scale(scale)) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(4.dp))
                .border(2.dp, if (focused) Brass else Night3, RoundedCornerShape(4.dp)),
        ) {
            AsyncImage(
                model = title.posterUrl,
                contentDescription = title.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().background(Night3),
            )
        }
        Text(
            text = title.name,
            color = if (focused) Bone else Ash,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
```

- [ ] **Step 2: Write the continue card**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/ContinueCard.kt`:

```kotlin
package com.ott.tv.ui.home.components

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
import com.ott.tv.data.model.ContinueItem
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val CardWidth = 240.dp

@Composable
fun ContinueCard(item: ContinueItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "continueScale")
    val fraction = if (item.durationSec > 0) item.percent.coerceIn(0, 100) / 100f else 0f

    Column(modifier = modifier.width(CardWidth).scale(scale)) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(4.dp))
                .border(2.dp, if (focused) Brass else Night3, RoundedCornerShape(4.dp)),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = item.title.backdropUrl ?: item.title.posterUrl,
                    contentDescription = item.title.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().background(Night3),
                )
                // Same brass progress treatment as the web rail.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .background(Brass),
                )
            }
        }
        Text(
            text = item.title.name,
            color = if (focused) Bone else Ash,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = item.label,
            color = Ash,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
```

- [ ] **Step 3: Write the channel card**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/ChannelCard.kt`:

```kotlin
package com.ott.tv.ui.home.components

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
import com.ott.tv.data.model.Channel
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.Night3

private val CardWidth = 180.dp

@Composable
fun ChannelCard(channel: Channel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "channelScale")

    Column(modifier = modifier.width(CardWidth).scale(scale)) {
        Surface(
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(4.dp))
                .border(2.dp, if (focused) Brass else Night3, RoundedCornerShape(4.dp)),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(Night3), contentAlignment = Alignment.Center) {
                if (channel.logoUrl != null) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                    )
                } else {
                    Text(text = channel.name, color = Bone, fontSize = 14.sp)
                }
            }
        }
        Text(
            text = channel.now?.title ?: channel.name,
            color = if (focused) Bone else Ash,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
```

- [ ] **Step 4: Write the rail row and the screen**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/RailRow.kt`:

```kotlin
package com.ott.tv.ui.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.foundation.lazy.list.TvLazyRow
import androidx.tv.foundation.lazy.list.items
import androidx.tv.material3.Text
import com.ott.tv.data.model.Rail
import com.ott.tv.ui.theme.AshDim
import com.ott.tv.ui.theme.Bone

@Composable
fun RailRow(rail: Rail, onTitleClick: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 48.dp, bottom = 10.dp),
        ) {
            Text(text = rail.title, color = Bone, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            rail.meta?.let { Text(text = it.uppercase(), color = AshDim, fontSize = 11.sp) }
        }

        TvLazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 48.dp),
        ) {
            rail.continueItems?.let { items ->
                items(items, key = { "${it.kind}:${it.id}" }) { item ->
                    ContinueCard(item = item, onClick = { onTitleClick(item.title.slug) })
                }
            }
            rail.channels?.let { channels ->
                items(channels, key = { it.id }) { channel ->
                    ChannelCard(channel = channel, onClick = { })
                }
            }
            rail.titles?.let { titles ->
                items(titles, key = { it.id }) { title ->
                    PosterCard(title = title, onClick = { onTitleClick(title.slug) })
                }
            }
        }
    }
}
```

Create `app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`:

```kotlin
package com.ott.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.items
import androidx.tv.material3.Text
import com.ott.tv.ui.home.components.RailRow
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun HomeScreen(
    onTitleClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is HomeUiState.Loading ->
                Text(text = "Loading…", color = Bone, modifier = Modifier.align(Alignment.Center))

            is HomeUiState.Error ->
                Text(text = current.message, color = Bone, modifier = Modifier.align(Alignment.Center))

            is HomeUiState.Loaded ->
                TvLazyColumn(
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(vertical = 32.dp),
                ) {
                    items(current.rails, key = { it.id }) { rail ->
                        RailRow(rail = rail, onTitleClick = onTitleClick)
                    }
                }
        }
    }
}
```

- [ ] **Step 5: Build and install**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew installDebug
```

Expected: BUILD SUCCESSFUL, installed on the Mi Box.

- [ ] **Step 6: Verify on the device**

```bash
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
"$ADB" shell am force-stop com.ott.tv
"$ADB" shell monkey -p com.ott.tv -c android.intent.category.LAUNCHER 1
sleep 6
"$ADB" exec-out screencap -p > /tmp/tv_home.png
```

Expected on screen: rails of poster cards with real catalogue data. Pressing left opens the rail; selecting Live/Movies/Series/Search shows the matching stub; selecting a poster shows the title stub; BACK returns to Home.

- [ ] **Step 7: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/
git commit -m "Add TV navigation shell and Home rails"
```

---

### Task 5: Hero, skeleton, and focused error recovery

**Files:**
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/HeroSection.kt`
- Create: `app/src/main/kotlin/com/ott/tv/ui/home/components/HomeSkeleton.kt`
- Modify: `app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`

**Interfaces:**
- Consumes: `HomeUiState`, `RailRow`, `TitleCard`.
- Produces: `HeroSection(title: TitleCard, onPlay: () -> Unit, onMoreInfo: () -> Unit)`, `HomeSkeleton()`.

- [ ] **Step 1: Write the hero**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/HeroSection.kt`:

```kotlin
package com.ott.tv.ui.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.ott.tv.data.model.TitleCard
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night3

/**
 * Static by design — the web hero's YouTube trailer has no Android TV equivalent.
 * Kept self-contained so a preview can be added later without reworking Home.
 */
@Composable
fun HeroSection(
    title: TitleCard,
    onPlay: () -> Unit,
    onMoreInfo: () -> Unit,
    modifier: Modifier = Modifier,
    /** Home drives initial focus here, so the screen opens with Play selected. */
    playFocusRequester: FocusRequester? = null,
) {
    val facts = listOfNotNull(
        title.rating?.replace('_', '-'),
        title.year?.toString(),
        title.genres.take(2).joinToString(" · ") { it.name }.takeIf { it.isNotBlank() },
    )

    Box(modifier = modifier.fillMaxWidth().height(360.dp).background(Night3)) {
        AsyncImage(
            model = title.backdropUrl ?: title.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.horizontalGradient(listOf(Night, Night.copy(alpha = 0.1f)))),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 48.dp, bottom = 28.dp)
                .width(520.dp),
        ) {
            // A title's own wordmark when it has one, its name otherwise — same rule
            // as the web hero.
            if (title.logoUrl != null) {
                AsyncImage(
                    model = title.logoUrl,
                    contentDescription = title.name,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    modifier = Modifier.height(72.dp),
                )
            } else {
                Text(
                    text = title.name,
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
            if (title.synopsis.isNotBlank()) {
                Text(
                    text = title.synopsis,
                    color = Ash,
                    fontSize = 13.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onPlay,
                    modifier = if (playFocusRequester != null) {
                        Modifier.focusRequester(playFocusRequester)
                    } else {
                        Modifier
                    },
                ) { Text(text = "Play") }
                Button(onClick = onMoreInfo) { Text(text = "More info") }
            }
        }
    }
}
```

- [ ] **Step 2: Write the skeleton**

Create `app/src/main/kotlin/com/ott/tv/ui/home/components/HomeSkeleton.kt`:

```kotlin
package com.ott.tv.ui.home.components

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
import com.ott.tv.ui.theme.Night3

/** Flat blocks in the shape of the real thing — matches the web title page's approach. */
@Composable
fun HomeSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(28.dp)) {
        Box(modifier = Modifier.fillMaxWidth().height(360.dp).background(Night3))
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .padding(start = 48.dp)
                        .width(160.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Night3),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(start = 48.dp),
                ) {
                    repeat(6) {
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(225.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Night3),
                        )
                    }
                }
            }
        }
    }
}
```

- [ ] **Step 3: Wire hero, skeleton and focused retry into HomeScreen**

Replace `app/src/main/kotlin/com/ott/tv/ui/home/HomeScreen.kt`:

```kotlin
package com.ott.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.items
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import com.ott.tv.ui.home.components.HeroSection
import com.ott.tv.ui.home.components.HomeSkeleton
import com.ott.tv.ui.home.components.RailRow
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night

@Composable
fun HomeScreen(
    onTitleClick: (String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    // Opening on Play rather than the first rail card: focusing a card below the
    // hero would immediately scroll the hero off screen. Rails are one D-pad press
    // down from here.
    val heroFocusRequester = remember { FocusRequester() }
    val hasBillboard = (state as? HomeUiState.Loaded)?.billboard != null
    LaunchedEffect(hasBillboard) {
        if (hasBillboard) runCatching { heroFocusRequester.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Night)) {
        when (val current = state) {
            is HomeUiState.Loading -> HomeSkeleton()

            is HomeUiState.Error -> HomeError(message = current.message, onRetry = viewModel::load)

            // A profile whose catalogue is empty would otherwise get a black screen
            // and no way to tell it apart from a failure.
            is HomeUiState.Loaded -> if (current.billboard == null && current.rails.isEmpty()) {
                Text(
                    text = "Nothing to watch here yet.",
                    color = Ash,
                    fontSize = 16.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                TvLazyColumn(
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    current.billboard?.let { billboard ->
                        item(key = "hero") {
                            HeroSection(
                                title = billboard,
                                onPlay = { onTitleClick(billboard.slug) },
                                onMoreInfo = { onTitleClick(billboard.slug) },
                                playFocusRequester = heroFocusRequester,
                            )
                        }
                    }
                    items(current.rails, key = { it.id }) { rail ->
                        RailRow(rail = rail, onTitleClick = onTitleClick)
                    }
                }
            }
        }
    }
}

/**
 * The retry button explicitly takes focus. The pairing screen shipped without this
 * and its "Try again" button is unreachable by remote — the screen is a dead end.
 */
@Composable
private fun HomeError(message: String, onRetry: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Column(
        modifier = Modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "Couldn't load home", color = Bone, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = Ash, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
        Button(onClick = onRetry, modifier = Modifier.focusRequester(focusRequester)) {
            Text(text = "Try again")
        }
    }
}
```

- [ ] **Step 4: Build, install and verify on the device**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew installDebug
ADB="$HOME/Library/Android/sdk/platform-tools/adb"
"$ADB" shell am force-stop com.ott.tv
"$ADB" shell monkey -p com.ott.tv -c android.intent.category.LAUNCHER 1
sleep 6
"$ADB" exec-out screencap -p > /tmp/tv_home_final.png
```

Expected: hero at the top with backdrop, name, facts, synopsis and Play / More info; rails beneath it. Stopping the API server and relaunching shows the error screen with a focused Try again that recovers when the server is back.

- [ ] **Step 5: Run the full unit suite**

```bash
cd apps/tv && export JAVA_HOME="$(brew --prefix openjdk@17)" && ./gradlew :app:testDebugUnitTest
```

Expected: PASS, 5 tests.

- [ ] **Step 6: Commit**

```bash
git add apps/tv/app/src/main/kotlin/com/ott/tv/ui/home/
git commit -m "Add TV Home hero, loading skeleton and focused error recovery"
```

---

## Deviations from the spec

The spec specifies a `CatalogRepository`. This plan drops it: `ProfilePickerViewModel`
already injects `ApiService` and `Json` directly and calls `safeCall(json) { }`, and
`SessionRepository` exists because session state is global, not as a general data-layer
pattern. `ApiService` is itself an interface, so it fakes cleanly in tests without a
second abstraction. One fewer layer, and it follows the codebase's existing grain.

The spec says initial focus goes to "the first card of the first rail". With a hero
above the rails that would scroll the hero off screen the instant Home opens, so
focus opens on the hero's Play button instead; the first rail is one press down.
When a profile has no billboard, the first rail card takes focus naturally.

package com.ott.tv.ui.home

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
import com.ott.tv.data.model.Rail
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.SearchResponse
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import com.ott.tv.data.progress.ProgressReporter
import com.ott.tv.util.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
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
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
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
    override suspend fun titleDetail(slug: String): TitleDetail = TODO("unused")
    override suspend fun browseByGenre(genre: String, perPage: Int) = TODO("unused")
    override suspend fun addToWatchlist(body: WatchlistRequest) = TODO("unused")
    override suspend fun removeFromWatchlist(titleId: String) = TODO("unused")
    override suspend fun createPlaybackSession(kind: String, id: String): PlaybackSession = TODO("unused")
    /** When set, a heartbeat hangs until it completes — stands in for a save still in flight. */
    var reportGate: CompletableDeferred<Unit>? = null
    override suspend fun reportProgress(body: HeartbeatRequest) {
        reportGate?.await()
    }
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

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    /** Not backgroundScope: advanceUntilIdle() skips work launched there (coroutines-test 1.8). */
    private fun TestScope.newReporter(api: FakeApiService) =
        ProgressReporter(api, json, CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)))

    private val billboard = TitleCard(id = "t1", type = "MOVIE", slug = "s", name = "Some Movie")
    private val rails = listOf(
        Rail(
            kind = "trending",
            id = "trending",
            title = "Trending now",
            titles = listOf(TitleCard(id = "t9", type = "MOVIE", slug = "x", name = "X")),
        ),
    )

    @Test
    fun `loads the home payload into Loaded`() = runTest {
        val api = FakeApiService { HomeResponse(billboard = billboard, rails = rails) }
        val viewModel = HomeViewModel(api, json, newReporter(api))

        advanceUntilIdle()

        // Cast rather than assertTrue(is …) — JUnit assertions do not smart-cast,
        // so the property reads below would not compile behind one.
        val state = viewModel.uiState.value as HomeUiState.Loaded
        assertEquals("Some Movie", state.billboard?.name)
        assertEquals("Trending now", state.rails.first().title)
    }

    @Test
    fun `drops rails the server sent with nothing in them`() = runTest {
        val empty = Rail(kind = "watchlist", id = "watchlist", title = "My list")
        val api = FakeApiService { HomeResponse(billboard = billboard, rails = rails + empty) }
        val viewModel = HomeViewModel(api, json, newReporter(api))

        advanceUntilIdle()

        val state = viewModel.uiState.value as HomeUiState.Loaded
        assertEquals(listOf("trending"), state.rails.map { it.id })
    }

    @Test
    fun `surfaces a failure as Error`() = runTest {
        val api = FakeApiService { throw IOException("boom") }
        val viewModel = HomeViewModel(api, json, newReporter(api))

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is HomeUiState.Error)
    }

    @Test
    fun `load retries after a failure`() = runTest {
        var shouldFail = true
        val api = FakeApiService {
            if (shouldFail) throw IOException("boom") else HomeResponse(billboard = billboard, rails = rails)
        }
        val viewModel = HomeViewModel(api, json, newReporter(api))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value is HomeUiState.Error)

        shouldFail = false
        viewModel.load()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is HomeUiState.Loaded)
        assertEquals(2, api.homeCallCount)
    }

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
}

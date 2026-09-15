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
    override suspend fun watchlist(): List<TitleCard> = TODO("unused")
}

class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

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
        val viewModel = HomeViewModel(api, json)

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
        val viewModel = HomeViewModel(api, json)

        advanceUntilIdle()

        val state = viewModel.uiState.value as HomeUiState.Loaded
        assertEquals(listOf("trending"), state.rails.map { it.id })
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

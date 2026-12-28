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
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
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

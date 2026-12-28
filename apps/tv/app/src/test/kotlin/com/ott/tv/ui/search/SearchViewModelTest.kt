package com.ott.tv.ui.search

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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var result: (q: String) -> SearchResponse,
) : ApiService {
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
    val queries = mutableListOf<String>()

    override suspend fun search(q: String): SearchResponse {
        queries.add(q)
        return result(q)
    }

    override suspend fun browse(
        type: String,
        genre: String?,
        language: String?,
        sort: String,
        cursor: String?,
        limit: Int,
    ): BrowseResponse = TODO("unused")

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
    override suspend fun reportProgress(body: HeartbeatRequest) = TODO("unused")
    override suspend fun watchlist(): List<TitleCard> = TODO("unused")
}

class SearchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun card(id: String) = TitleCard(id = id, type = "MOVIE", slug = id, name = id)

    private fun results(vararg ids: String) = SearchResponse(
        query = "ignored",
        titles = ids.map { card(it) },
    )

    @Test
    fun `starts Idle with an empty query`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)

        assertEquals("", viewModel.query.value)
        assertTrue(viewModel.uiState.value is SearchUiState.Idle)
        assertTrue(api.queries.isEmpty())
    }

    @Test
    fun `a single character never reaches the API`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)

        viewModel.append('a')
        advanceUntilIdle()

        assertEquals("a", viewModel.query.value)
        assertTrue(api.queries.isEmpty())
        assertTrue(viewModel.uiState.value is SearchUiState.Idle)
    }

    @Test
    fun `two characters search and land as Results`() = runTest {
        val api = FakeApiService(result = { results("t1", "t2") })
        val viewModel = SearchViewModel(api, json)

        viewModel.append('a')
        viewModel.append('b')
        advanceUntilIdle()

        assertEquals(listOf("ab"), api.queries)
        val state = viewModel.uiState.value as SearchUiState.Results
        assertEquals("ab", state.query)
        assertEquals(listOf("t1", "t2"), state.titles.map { it.id })
        assertFalse(state.isSearching)
    }

    @Test
    fun `rapid keypresses collapse into one request for the final query`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)

        viewModel.append('a')
        viewModel.append('b')
        viewModel.append('c')
        viewModel.append('d')
        advanceUntilIdle()

        assertEquals(listOf("abcd"), api.queries)
    }

    @Test
    fun `keeps the previous results on screen while the next search is in flight`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)
        viewModel.append('a')
        viewModel.append('b')
        advanceUntilIdle()

        viewModel.append('c')

        val state = viewModel.uiState.value as SearchUiState.Results
        assertTrue(state.isSearching)
        assertEquals(listOf("t1"), state.titles.map { it.id })
    }

    @Test
    fun `backspacing below the minimum returns to Idle`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)
        viewModel.append('a')
        viewModel.append('b')
        advanceUntilIdle()

        viewModel.backspace()
        advanceUntilIdle()

        assertEquals("a", viewModel.query.value)
        assertTrue(viewModel.uiState.value is SearchUiState.Idle)
        assertEquals(listOf("ab"), api.queries)
    }

    @Test
    fun `backspace on an empty query is a no-op`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)

        viewModel.backspace()
        advanceUntilIdle()

        assertEquals("", viewModel.query.value)
        assertTrue(api.queries.isEmpty())
    }

    @Test
    fun `space is ignored while the query is empty and appended after that`() = runTest {
        val api = FakeApiService(result = { results("t1") })
        val viewModel = SearchViewModel(api, json)

        viewModel.space()
        assertEquals("", viewModel.query.value)

        viewModel.append('a')
        viewModel.space()
        viewModel.append('b')
        advanceUntilIdle()

        assertEquals("a b", viewModel.query.value)
        assertEquals(listOf("a b"), api.queries)
    }

    @Test
    fun `surfaces a failure as Error`() = runTest {
        val api = FakeApiService(result = { throw IOException("boom") })
        val viewModel = SearchViewModel(api, json)

        viewModel.append('a')
        viewModel.append('b')
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is SearchUiState.Error)
    }

    @Test
    fun `an empty result set is still Results, not Error`() = runTest {
        val api = FakeApiService(result = { SearchResponse(query = "zz", titles = emptyList()) })
        val viewModel = SearchViewModel(api, json)

        viewModel.append('z')
        viewModel.append('z')
        advanceUntilIdle()

        val state = viewModel.uiState.value as SearchUiState.Results
        assertTrue(state.titles.isEmpty())
        assertEquals("zz", state.query)
    }
}

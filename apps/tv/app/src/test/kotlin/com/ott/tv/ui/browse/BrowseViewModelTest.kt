package com.ott.tv.ui.browse

import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.BrowseFacets
import com.ott.tv.data.model.BrowseResponse
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.FacetBucket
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var result: (genre: String?, language: String?, sort: String, cursor: String?) -> BrowseResponse,
) : ApiService {
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
    val calls = mutableListOf<Triple<String?, String?, String>>()

    override suspend fun browse(
        type: String,
        genre: String?,
        language: String?,
        sort: String,
        cursor: String?,
        limit: Int,
    ): BrowseResponse {
        calls.add(Triple(genre, language, sort))
        return result(genre, language, sort, cursor)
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
    override suspend fun reportProgress(body: HeartbeatRequest) = TODO("unused")
    override suspend fun search(q: String): SearchResponse = TODO("unused")
    override suspend fun watchlist(): List<TitleCard> = TODO("unused")
}

class BrowseViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun card(id: String) = TitleCard(id = id, type = "MOVIE", slug = id, name = id)

    private fun page(items: List<TitleCard>, nextCursor: String?) = BrowseResponse(
        items = items,
        nextCursor = nextCursor,
        total = items.size,
        facets = BrowseFacets(
            genre = listOf(FacetBucket("comedy", "Comedy", 10)),
            language = listOf(FacetBucket("en", "English", 20)),
        ),
    )

    @Test
    fun `initialize loads the first page with default filters`() = runTest {
        val api = FakeApiService(result = { _, _, _, _ -> page(listOf(card("t1"), card("t2")), "t2") })
        val viewModel = BrowseViewModel(api, json)

        viewModel.initialize("MOVIE")
        advanceUntilIdle()

        val state = viewModel.uiState.value as BrowseUiState.Loaded
        assertEquals(2, state.items.size)
        assertEquals("t2", state.nextCursor)
        assertNull(state.genre)
        assertNull(state.language)
        assertEquals("recent", state.sort)
        assertEquals("Comedy", state.facets.genre.first().label)
    }

    @Test
    fun `initialize only loads once even if called again`() = runTest {
        var callCount = 0
        val api = FakeApiService(result = { _, _, _, _ -> callCount++; page(listOf(card("t1")), null) })
        val viewModel = BrowseViewModel(api, json)

        viewModel.initialize("MOVIE")
        advanceUntilIdle()
        viewModel.initialize("MOVIE")
        advanceUntilIdle()

        assertEquals(1, callCount)
    }

    @Test
    fun `surfaces a fetch failure as Error`() = runTest {
        val api = FakeApiService(result = { _, _, _, _ -> throw IOException("boom") })
        val viewModel = BrowseViewModel(api, json)

        viewModel.initialize("MOVIE")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is BrowseUiState.Error)
    }

    @Test
    fun `setGenre resets the list and refetches with the new filter`() = runTest {
        val api = FakeApiService(result = { genre, _, _, _ ->
            if (genre == "comedy") page(listOf(card("c1")), null) else page(listOf(card("t1"), card("t2")), "t2")
        })
        val viewModel = BrowseViewModel(api, json)
        viewModel.initialize("MOVIE")
        advanceUntilIdle()

        viewModel.setGenre("comedy")
        advanceUntilIdle()

        val state = viewModel.uiState.value as BrowseUiState.Loaded
        assertEquals(1, state.items.size)
        assertEquals("c1", state.items.first().id)
        assertEquals("comedy", state.genre)
    }

    @Test
    fun `clearFilters resets genre, language, and sort together`() = runTest {
        val api = FakeApiService(result = { _, _, _, _ -> page(listOf(card("t1")), null) })
        val viewModel = BrowseViewModel(api, json)
        viewModel.initialize("MOVIE")
        advanceUntilIdle()
        viewModel.setGenre("comedy")
        advanceUntilIdle()
        viewModel.setLanguage("en")
        advanceUntilIdle()
        viewModel.setSort("title")
        advanceUntilIdle()

        viewModel.clearFilters()
        advanceUntilIdle()

        val state = viewModel.uiState.value as BrowseUiState.Loaded
        assertNull(state.genre)
        assertNull(state.language)
        assertEquals("recent", state.sort)
    }

    @Test
    fun `loadMore appends items using the previous cursor`() = runTest {
        val api = FakeApiService(result = { _, _, _, cursor ->
            if (cursor == null) page(listOf(card("t1"), card("t2")), "t2") else page(listOf(card("t3")), null)
        })
        val viewModel = BrowseViewModel(api, json)
        viewModel.initialize("MOVIE")
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()

        val state = viewModel.uiState.value as BrowseUiState.Loaded
        assertEquals(listOf("t1", "t2", "t3"), state.items.map { it.id })
        assertNull(state.nextCursor)
        assertFalse(state.isLoadingMore)
    }

    @Test
    fun `loadMore is a no-op once nextCursor is null`() = runTest {
        var callCount = 0
        val api = FakeApiService(result = { _, _, _, _ -> callCount++; page(listOf(card("t1")), null) })
        val viewModel = BrowseViewModel(api, json)
        viewModel.initialize("MOVIE")
        advanceUntilIdle()
        assertEquals(1, callCount)

        viewModel.loadMore()
        advanceUntilIdle()

        assertEquals(1, callCount)
    }
}

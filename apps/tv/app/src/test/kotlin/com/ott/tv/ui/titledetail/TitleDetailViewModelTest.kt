package com.ott.tv.ui.titledetail

import androidx.lifecycle.SavedStateHandle
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.BrowseResponse
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.Genre
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.Paginated
import com.ott.tv.data.model.PlaybackSession
import com.ott.tv.data.model.Profile
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.Resume
import com.ott.tv.data.model.SearchResponse
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import com.ott.tv.data.progress.ProgressReporter
import com.ott.tv.util.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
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

    /** Not backgroundScope: advanceUntilIdle() skips work launched there (coroutines-test 1.8). */
    private fun TestScope.newViewModel(api: FakeApiService) = TitleDetailViewModel(
        api,
        json,
        ProgressReporter(api, json, CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))),
        savedStateHandle(),
    )

    @Test
    fun `loads detail and more-like-this, excluding self and capping at 8`() = runTest {
        val self = detail(id = "t1")
        val others = (2..10).map { TitleCard(id = "t$it", type = "MOVIE", slug = "s$it", name = "Title $it") }
        val api = FakeApiService(
            detailResult = { self },
            browseResult = { Paginated(listOf(TitleCard(self.id, self.type, self.slug, self.name)) + others, 1, 12, others.size + 1, 1) },
        )
        val viewModel = newViewModel(api)

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertEquals("Some Movie", state.detail.name)
        assertEquals(8, state.moreLikeThis.size)
        assertTrue(state.moreLikeThis.none { it.id == "t1" })
    }

    @Test
    fun `has no more-like-this when the title has no genres`() = runTest {
        val api = FakeApiService(detailResult = { detail(genres = emptyList()) })
        val viewModel = newViewModel(api)

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertTrue(state.moreLikeThis.isEmpty())
    }

    @Test
    fun `surfaces a detail fetch failure as Error`() = runTest {
        val api = FakeApiService(detailResult = { throw IOException("boom") })
        val viewModel = newViewModel(api)

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is TitleDetailUiState.Error)
    }

    @Test
    fun `a more-like-this failure still loads the detail`() = runTest {
        val api = FakeApiService(
            detailResult = { detail() },
            browseResult = { throw IOException("boom") },
        )
        val viewModel = newViewModel(api)

        advanceUntilIdle()

        val state = viewModel.uiState.value as TitleDetailUiState.Loaded
        assertTrue(state.moreLikeThis.isEmpty())
    }

    @Test
    fun `toggling watchlist optimistically flips state then persists`() = runTest {
        val api = FakeApiService(detailResult = { detail(inWatchlist = false) })
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        viewModel.toggleWatchlist()
        assertTrue((viewModel.uiState.value as TitleDetailUiState.Loaded).detail.inWatchlist)

        advanceUntilIdle()
        assertEquals(listOf("t1"), api.addedTitleIds)
    }

    @Test
    fun `a failed watchlist toggle rolls back`() = runTest {
        val api = FakeApiService(detailResult = { detail(inWatchlist = false) }, watchlistShouldFail = true)
        val viewModel = newViewModel(api)
        advanceUntilIdle()

        viewModel.toggleWatchlist()
        advanceUntilIdle()

        assertFalse((viewModel.uiState.value as TitleDetailUiState.Loaded).detail.inWatchlist)
    }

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
}

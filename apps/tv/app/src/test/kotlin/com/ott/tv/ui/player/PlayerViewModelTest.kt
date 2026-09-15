package com.ott.tv.ui.player

import androidx.lifecycle.SavedStateHandle
import com.ott.tv.data.api.ApiService
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.BrowseResponse
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.Paginated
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
    var sessionResult: () -> PlaybackSession,
) : ApiService {
    var sessionCallCount = 0
    var reportedProgress = mutableListOf<HeartbeatRequest>()

    override suspend fun createPlaybackSession(kind: String, id: String): PlaybackSession {
        sessionCallCount++
        return sessionResult()
    }
    override suspend fun reportProgress(body: HeartbeatRequest) {
        reportedProgress.add(body)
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

class PlayerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun session(
        isLive: Boolean = false,
        expiresAt: Long = 2_000_000_000_000L,
        nextEpisodeId: String? = null,
        creditsLeadSec: Int? = null,
    ) = PlaybackSession(
        kind = "movie", id = "t1", manifestUrl = "https://cdn/playlist.m3u8", isLive = isLive,
        expiresAt = expiresAt, startPositionSec = 120, durationSec = 3600, title = "Some Movie",
        nextEpisodeId = nextEpisodeId, creditsLeadSec = creditsLeadSec,
    )

    private fun savedStateHandle(kind: String = "movie", id: String = "t1") =
        SavedStateHandle(mapOf("kind" to kind, "id" to id))

    @Test
    fun `loads the session into Loaded`() = runTest {
        val api = FakeApiService(sessionResult = { session() })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        val state = viewModel.uiState.value as PlayerUiState.Loaded
        assertEquals("Some Movie", state.session.title)
        assertEquals(1, api.sessionCallCount)
    }

    @Test
    fun `surfaces a session fetch failure as Error`() = runTest {
        val api = FakeApiService(sessionResult = { throw IOException("boom") })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())

        advanceUntilIdle()

        assertTrue(viewModel.uiState.value is PlayerUiState.Error)
    }

    @Test
    fun `onPlayerError transitions a loaded session to Error`() = runTest {
        val api = FakeApiService(sessionResult = { session() })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        viewModel.onPlayerError("Unsupported stream")

        val state = viewModel.uiState.value as PlayerUiState.Error
        assertEquals("Unsupported stream", state.message)
    }

    @Test
    fun `reportProgress sends the exact heartbeat payload`() = runTest {
        val api = FakeApiService(sessionResult = { session() })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        viewModel.reportProgress(positionSec = 305, durationSec = 3600)
        advanceUntilIdle()

        assertEquals(1, api.reportedProgress.size)
        val body = api.reportedProgress.first()
        assertEquals("movie", body.kind)
        assertEquals("t1", body.id)
        assertEquals(305, body.positionSec)
        assertEquals(3600, body.durationSec)
    }

    @Test
    fun `reportProgress is skipped for a live session`() = runTest {
        val api = FakeApiService(sessionResult = { session(isLive = true) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        viewModel.reportProgress(positionSec = 10, durationSec = 0)
        advanceUntilIdle()

        assertTrue(api.reportedProgress.isEmpty())
    }

    @Test
    fun `remintIfNeeded re-fetches when within 60s of expiry`() = runTest {
        val now = 2_000_000_000_000L
        val api = FakeApiService(sessionResult = { session(expiresAt = now + 30_000) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()
        assertEquals(1, api.sessionCallCount)

        viewModel.remintIfNeeded(nowMs = now)
        advanceUntilIdle()

        assertEquals(2, api.sessionCallCount)
    }

    @Test
    fun `remintIfNeeded does nothing when comfortably valid`() = runTest {
        val now = 2_000_000_000_000L
        val api = FakeApiService(sessionResult = { session(expiresAt = now + 600_000) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()
        assertEquals(1, api.sessionCallCount)

        viewModel.remintIfNeeded(nowMs = now)
        advanceUntilIdle()

        assertEquals(1, api.sessionCallCount)
    }

    @Test
    fun `shouldShowNextEpisodePrompt is true within the credits lead time for a series`() = runTest {
        val api = FakeApiService(sessionResult = { session(nextEpisodeId = "e2", creditsLeadSec = 45) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        assertTrue(viewModel.shouldShowNextEpisodePrompt(positionSec = 1460, durationSec = 1500))
        assertFalse(viewModel.shouldShowNextEpisodePrompt(positionSec = 1000, durationSec = 1500))
    }

    @Test
    fun `shouldShowNextEpisodePrompt falls back to a 60s default lead time`() = runTest {
        val api = FakeApiService(sessionResult = { session(nextEpisodeId = "e2", creditsLeadSec = null) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        assertTrue(viewModel.shouldShowNextEpisodePrompt(positionSec = 1445, durationSec = 1500))
        assertFalse(viewModel.shouldShowNextEpisodePrompt(positionSec = 1400, durationSec = 1500))
    }

    @Test
    fun `shouldShowNextEpisodePrompt is false when there is no next episode`() = runTest {
        val api = FakeApiService(sessionResult = { session(nextEpisodeId = null) })
        val viewModel = PlayerViewModel(api, json, savedStateHandle())
        advanceUntilIdle()

        assertFalse(viewModel.shouldShowNextEpisodePrompt(positionSec = 1499, durationSec = 1500))
    }
}

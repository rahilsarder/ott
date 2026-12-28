package com.ott.tv.data.progress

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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeApiService(
    var onReport: suspend (HeartbeatRequest) -> Unit = {},
) : ApiService {
    override suspend fun channels(): List<com.ott.tv.data.model.ChannelGroup> = emptyList()
    val reported = mutableListOf<HeartbeatRequest>()

    override suspend fun reportProgress(body: HeartbeatRequest) {
        onReport(body)
        reported.add(body)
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

class ProgressReporterTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val json = Json { ignoreUnknownKeys = true }

    /** Not backgroundScope: in coroutines-test 1.8, advanceUntilIdle() deliberately skips work
     *  launched there, so a heartbeat sent from it would never run. A plain scope on the test's
     *  scheduler is driven normally and, unlike the TestScope itself, can hold a hung request
     *  without making the test wait for it. */
    private fun TestScope.reporterScope() = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))

    @Test
    fun `report sends the heartbeat`() = runTest {
        val api = FakeApiService()
        val reporter = ProgressReporter(api, json, reporterScope())

        reporter.report(kind = "episode", id = "e3", positionSec = 4, durationSec = 3000)
        advanceUntilIdle()

        assertEquals(listOf(HeartbeatRequest("episode", "e3", 4, 3000)), api.reported)
    }

    @Test
    fun `report drops a heartbeat whose duration is not known yet`() = runTest {
        val api = FakeApiService()
        val reporter = ProgressReporter(api, json, reporterScope())

        reporter.report(kind = "episode", id = "e3", positionSec = 0, durationSec = 0)
        advanceUntilIdle()

        assertTrue(api.reported.isEmpty())
    }

    @Test
    fun `a failed heartbeat is swallowed`() = runTest {
        val api = FakeApiService(onReport = { throw IOException("offline") })
        val reporter = ProgressReporter(api, json, reporterScope())

        reporter.report(kind = "movie", id = "m1", positionSec = 10, durationSec = 100)
        advanceUntilIdle()

        assertTrue(api.reported.isEmpty())
    }

    @Test
    fun `awaitPending waits for an in-flight heartbeat`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val api = FakeApiService(onReport = { gate.await() })
        val reporter = ProgressReporter(api, json, reporterScope())
        reporter.report(kind = "episode", id = "e2", positionSec = 2990, durationSec = 3039)

        var finished = false
        launch { reporter.awaitPending(); finished = true }
        runCurrent()
        assertFalse(finished)

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(finished)
        // Released by the heartbeat completing, not by the timeout elapsing.
        assertEquals(1, api.reported.size)
        assertEquals(0L, testScheduler.currentTime)
    }

    @Test
    fun `awaitPending gives up after its timeout`() = runTest {
        val api = FakeApiService(onReport = { awaitCancellation() })
        val reporter = ProgressReporter(api, json, reporterScope())
        reporter.report(kind = "episode", id = "e2", positionSec = 10, durationSec = 100)

        var finished = false
        launch { reporter.awaitPending(timeoutMs = 2_000); finished = true }
        advanceTimeBy(1_999)
        runCurrent()
        assertFalse(finished)

        advanceTimeBy(2)
        runCurrent()
        assertTrue(finished)
    }
}

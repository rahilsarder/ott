package com.ott.tv.data.progress

import com.ott.tv.data.api.ApiService
import com.ott.tv.data.api.safeCall
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json

private const val DEFAULT_AWAIT_TIMEOUT_MS = 2_000L

/**
 * Sends watch-progress heartbeats on the application scope rather than a screen's: the most
 * important one is sent as the player closes ("Play next episode", Back), and a request tied to
 * that screen's ViewModel was cancelled the moment the ViewModel was cleared.
 */
@Singleton
class ProgressReporter @Inject constructor(
    private val api: ApiService,
    private val json: Json,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val pending = mutableSetOf<Job>()

    /** Best-effort. A heartbeat with no known duration is dropped: the server can't place it,
     *  and a 0-length row would never count as in progress anyway. */
    fun report(kind: String, id: String, positionSec: Int, durationSec: Int) {
        if (durationSec <= 0) return
        // LAZY so the job is registered before it can possibly finish — otherwise a fast
        // completion could run its removal before the add and leave a stale entry behind.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                safeCall(json) { api.reportProgress(HeartbeatRequest(kind, id, positionSec, durationSec)) }
            } catch (_: Exception) {
                // A missed heartbeat is not worth surfacing; the next one supersedes it.
            }
        }
        synchronized(pending) { pending += job }
        job.invokeOnCompletion { synchronized(pending) { pending -= job } }
        job.start()
    }

    /** Lets a screen re-fetch progress-derived data (Carry on watching, Resume) only after the
     *  save that changed it has landed. Capped, so a hung request can't stall the screen. */
    suspend fun awaitPending(timeoutMs: Long = DEFAULT_AWAIT_TIMEOUT_MS) {
        val inFlight = synchronized(pending) { pending.toList() }
        if (inFlight.isEmpty()) return
        withTimeoutOrNull(timeoutMs) { inFlight.joinAll() }
    }
}

package com.ott.tv.ui.player

import android.content.Context
import android.os.Looper
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.text.TextOutput
import java.util.concurrent.atomic.AtomicLong

const val SUBTITLE_STEP_MS = 500L
private const val SUBTITLE_LIMIT_MS = 10_000L

fun nudgeSubtitleDelay(currentMs: Long, deltaMs: Long): Long =
    (currentMs + deltaMs).coerceIn(-SUBTITLE_LIMIT_MS, SUBTITLE_LIMIT_MS)

/** "0.0 s", "+0.5 s", "−1.0 s". Positive means the text appears later. */
fun subtitleDelayLabel(ms: Long): String {
    val sign = if (ms > 0) "+" else if (ms < 0) "−" else ""
    val abs = kotlin.math.abs(ms)
    return "$sign${abs / 1000}.${(abs % 1000) / 100} s"
}

/**
 * ExoPlayer has no subtitle offset. The text renderer is therefore told a slightly different
 * time from the rest of the player: earlier to show lines later, later to show them sooner.
 * [delayUs] is read on the playback thread.
 */
private class DelayedRenderer(private val inner: Renderer, private val delayUs: AtomicLong) : Renderer by inner {
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) =
        inner.render(positionUs - delayUs.get(), elapsedRealtimeUs)
}

class SubtitleDelayRenderersFactory(context: Context, private val delayUs: AtomicLong) : DefaultRenderersFactory(context) {
    override fun buildTextRenderers(
        context: Context,
        output: TextOutput,
        outputLooper: Looper,
        extensionRendererMode: Int,
        out: ArrayList<Renderer>,
    ) {
        val built = ArrayList<Renderer>()
        super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, built)
        built.forEach { out.add(DelayedRenderer(it, delayUs)) }
    }
}

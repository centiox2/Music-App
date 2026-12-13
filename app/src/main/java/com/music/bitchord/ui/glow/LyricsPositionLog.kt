package com.music.bitchord.ui.glow

import android.util.Log

/**
 * One line a second, while the lyrics read the position during playback, describing how the
 * player's reading moves, so a lyric timing problem can be diagnosed from the app's own log
 * (Settings → Logs) without a computer. A line looks like:
 *
 * `1.00s reads=118 gapMax=17ms src=player:118 | changes=3 step=329..341ms stillMax=342ms back=0 | snap behind=12ms ahead=4ms`
 *
 * - `reads`, `gapMax`: how often the lyrics asked, and the longest pause between asks.
 * - `src`: where the reading came from (`player` direct, the `controller`'s estimate, `polled`,
 *   or `cast`), with `why` saying why the direct read was refused.
 * - `changes`, `step`, `stillMax`, `back`: how often the reading actually changed, by how much,
 *   the longest it stood still, and how often it went backwards.
 * - `snap`: when a new reading arrived, how far it was ahead of (`behind`: the lyrics were late)
 *   or behind (`ahead`: the lyrics had run early) what the lyrics showed just before.
 */
internal class LyricsPositionLog {
    private var windowStart = 0L
    private var reads = 0
    private var lastReadNanos = 0L
    private var readGapMaxMs = 0L
    private val sources = LinkedHashMap<String, Int>()
    private var why: String? = null

    private var lastReading = Long.MIN_VALUE
    private var lastChangeNanos = 0L
    private var lastShown = Long.MIN_VALUE
    private var changes = 0
    private var stepMin = Long.MAX_VALUE
    private var stepMax = 0L
    private var stillMaxMs = 0L
    private var backSteps = 0
    private var behindMax = 0L
    private var aheadMax = 0L

    fun record(nowNanos: Long, reading: Long, shown: Long, source: String, whyNotPlayer: String?) {
        if (windowStart == 0L) windowStart = nowNanos
        reads++
        sources[source] = (sources[source] ?: 0) + 1
        if (whyNotPlayer != null) why = whyNotPlayer
        if (lastReadNanos != 0L) readGapMaxMs = maxOf(readGapMaxMs, (nowNanos - lastReadNanos) / 1_000_000L)
        lastReadNanos = nowNanos

        if (reading != lastReading) {
            if (lastReading != Long.MIN_VALUE) {
                val step = reading - lastReading
                if (step < 0) {
                    backSteps++
                } else {
                    stepMin = minOf(stepMin, step)
                    stepMax = maxOf(stepMax, step)
                }
                stillMaxMs = maxOf(stillMaxMs, (nowNanos - lastChangeNanos) / 1_000_000L)
                if (lastShown != Long.MIN_VALUE) {
                    val snap = reading - lastShown
                    if (snap > 0) behindMax = maxOf(behindMax, snap) else aheadMax = maxOf(aheadMax, -snap)
                }
            }
            changes++
            lastReading = reading
            lastChangeNanos = nowNanos
        }
        lastShown = shown

        val windowNanos = nowNanos - windowStart
        if (windowNanos >= 1_000_000_000L) {
            Log.i(
                TAG,
                "%.2fs reads=%d gapMax=%dms src=%s%s | changes=%d step=%s stillMax=%dms back=%d | snap behind=%dms ahead=%dms".format(
                    windowNanos / 1e9,
                    reads,
                    readGapMaxMs,
                    sources.entries.joinToString(",") { "${it.key}:${it.value}" },
                    why?.let { " why=$it" }.orEmpty(),
                    changes,
                    if (stepMin == Long.MAX_VALUE) "-" else "$stepMin..${stepMax}ms",
                    stillMaxMs,
                    backSteps,
                    behindMax,
                    aheadMax,
                ),
            )
            startWindow(nowNanos)
        }
    }

    /** Not playing: nothing to measure, and the next play starts a fresh window. */
    fun pause() {
        startWindow(0L)
        lastReadNanos = 0L
        lastReading = Long.MIN_VALUE
        lastShown = Long.MIN_VALUE
    }

    private fun startWindow(nowNanos: Long) {
        windowStart = nowNanos
        reads = 0
        readGapMaxMs = 0L
        sources.clear()
        why = null
        changes = 0
        stepMin = Long.MAX_VALUE
        stepMax = 0L
        stillMaxMs = 0L
        backSteps = 0
        behindMax = 0L
        aheadMax = 0L
    }

    private companion object {
        const val TAG = "SonderLyrics"
    }
}

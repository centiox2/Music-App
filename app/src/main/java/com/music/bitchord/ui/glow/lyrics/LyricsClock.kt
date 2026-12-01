package com.music.bitchord.ui.glow.lyrics

import kotlin.math.abs

/**
 * The position the lyrics run on, fed to Metrolist's view as its live reader.
 *
 * The player's position moves in steps: BitChord's audio output reports it in buffer-sized
 * jumps, more so on Bluetooth, and the controller only estimates between updates. Metrolist's
 * clock shows whatever its reader returns each frame, so a stepped reader made the word fill
 * jerk forward. This clock runs at normal speed between readings and eases into any difference
 * (about a fifth of a second to close it), never runs backwards or stops, and jumps at once only
 * for a real seek or a new song. (Sonder's earlier lyrics engine used the same clock.)
 */
class LyricsClock {
    private var shown = Long.MIN_VALUE
    private var exact = 0.0
    private var lastNanos = 0L

    fun next(reported: Long, playing: Boolean, nowNanos: Long = System.nanoTime()): Long {
        // Several position readers ask within the same frame; they all get the same answer, and
        // the easing advances once per frame rather than once per caller.
        if (shown != Long.MIN_VALUE && nowNanos - lastNanos < SAME_FRAME_NANOS) return shown
        if (shown == Long.MIN_VALUE || !playing) {
            exact = reported.toDouble()
        } else {
            val elapsed = (nowNanos - lastNanos) / 1_000_000.0
            val predicted = exact + elapsed
            val error = reported - predicted
            exact = if (abs(error) > SEEK_MS) {
                reported.toDouble()
            } else {
                // Eased in, and never backwards or stopped: a lead is closed by running at no
                // less than half speed, so the highlight slows a little rather than freezing.
                maxOf(predicted + error * EASE, exact + elapsed * MIN_RATE)
            }
        }
        lastNanos = nowNanos
        shown = exact.toLong()
        return shown
    }

    private companion object {
        const val SEEK_MS = 1500L
        const val EASE = 0.08
        const val MIN_RATE = 0.5
        const val SAME_FRAME_NANOS = 4_000_000L
    }
}

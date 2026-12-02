package com.music.bitchord.ui.glow.lyrics

import kotlin.math.abs

/**
 * The position the lyrics run on, fed to Metrolist's view as its live reader.
 *
 * Metrolist's clock shows whatever its reader returns each frame, so any unevenness in the
 * reader is unevenness in the word fill. The player's position is not even frame to frame: it
 * is an estimate the player re-anchors every few milliseconds (and in larger steps on
 * Bluetooth or through BitChord's output), so it wobbles by ±10–20 ms around the truth.
 *
 * This clock moves at a steady rate and steers that rate, never its position: it runs at the
 * playback speed plus a small correction (at most ±[MAX_CORRECTION]) proportional to how far it
 * is from the player, so it closes a gap over about [TIME_CONSTANT_MS] without a visible change
 * of pace. Per-frame wobble moves the rate by a percent or two, which the eye can't see; an
 * earlier version eased the position itself by 8 % of the gap each frame, which at 120 Hz turned
 * the same wobble into ±20 % speed changes and read as jumpy words. It never runs backwards, and
 * jumps only for a seek, a new song or a resume.
 */
class LyricsClock {
    private var shown = Long.MIN_VALUE
    private var exact = 0.0
    private var lastNanos = 0L
    private var wasPlaying = false

    fun next(reported: Long, playing: Boolean, nowNanos: Long = System.nanoTime(), speed: Float = 1f): Long {
        // Several position readers ask within the same frame; they all get the same answer, and
        // the clock advances once per frame rather than once per caller.
        if (shown != Long.MIN_VALUE && playing == wasPlaying && nowNanos - lastNanos < SAME_FRAME_NANOS) return shown
        val elapsed = (nowNanos - lastNanos) / 1_000_000.0
        val anchor = shown == Long.MIN_VALUE || !playing || !wasPlaying ||
            // The app was busy for a while: the player knows better than an extrapolation.
            elapsed > MAX_FRAME_MS ||
            abs(reported - exact) > SEEK_MS
        if (anchor) {
            exact = reported.toDouble()
            shown = reported
        } else {
            val correction = ((reported - exact) / TIME_CONSTANT_MS).coerceIn(-MAX_CORRECTION, MAX_CORRECTION)
            exact += elapsed * speed * (1.0 + correction)
            // Never backwards (the rate is at least 92 % of the playback speed anyway).
            shown = maxOf(shown, exact.toLong())
        }
        lastNanos = nowNanos
        wasPlaying = playing
        return shown
    }

    private companion object {
        /** Further off than this is a seek (or a new song), not drift. */
        const val SEEK_MS = 500L
        /** How quickly a gap closes: 300 ms behind runs ~8 % fast for a while. */
        const val TIME_CONSTANT_MS = 1_000.0
        /** The most the rate is ever changed by, so the change is never visible. */
        const val MAX_CORRECTION = 0.08
        /** A gap between frames longer than this (the app was busy) re-anchors on the player. */
        const val MAX_FRAME_MS = 250.0
        const val SAME_FRAME_NANOS = 4_000_000L
    }
}

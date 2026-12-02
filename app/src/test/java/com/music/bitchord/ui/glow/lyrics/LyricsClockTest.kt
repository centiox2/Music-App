package com.music.bitchord.ui.glow.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LyricsClockTest {
    private val frame = 8_333_333L // 120 Hz
    private val frameMs = frame / 1_000_000.0

    /** Runs [frames] frames of real playback and returns what the clock showed each frame. */
    private fun run(frames: Int, report: (real: Double, i: Int) -> Long): Pair<List<Long>, Double> {
        val clock = LyricsClock()
        var real = 10_000.0
        var now = 1_000_000_000L
        val shown = mutableListOf<Long>()
        repeat(frames) { i ->
            real += frameMs
            now += frame
            shown += clock.next(report(real, i), playing = true, nowNanos = now)
        }
        return shown to real
    }

    private fun assertEven(shown: List<Long>, real: Double, label: String) {
        // After a second to settle: every frame moves forward by a frame's time, give or take a
        // millisecond of rounding and the few-percent rate steer. No stalls, no leaps.
        val steps = shown.zipWithNext { a, b -> b - a }.drop(120)
        assertTrue("$label: a frame stalled or went back: ${steps.min()}", steps.min() >= 7)
        assertTrue("$label: a frame leapt: ${steps.max()}", steps.max() <= 10)
        assertTrue("$label: drifted from the song by ${shown.last() - real}", kotlin.math.abs(shown.last() - real) < 60)
    }

    @Test
    fun jitteryReadingsComeOutEven() {
        val random = Random(7)
        // The player's estimate wobbles ±20 ms around the truth.
        val (shown, real) = run(1_200) { r, _ -> (r + random.nextInt(-20, 21)).toLong() }
        assertEven(shown, real, "jitter")
    }

    @Test
    fun steppedReadingsComeOutEven() {
        // Reported in 100 ms steps, as on Bluetooth.
        val (shown, real) = run(1_200) { r, _ -> (r / 100).toLong() * 100 }
        assertEven(shown, real, "steps")
    }

    @Test
    fun aSeekJumpsAtOnce() {
        val clock = LyricsClock()
        clock.next(5_000, true, 1_000_000_000L)
        assertEquals(60_000L, clock.next(60_000, true, 1_000_000_000L + frame))
    }

    @Test
    fun pausedShowsThePlayersPosition() {
        val clock = LyricsClock()
        clock.next(5_000, true, 1_000_000_000L)
        assertEquals(4_000L, clock.next(4_000, false, 1_000_000_000L + frame))
    }
}

package com.music.bitchord.ui.glow.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsClockTest {
    private val frame = 8_333_333L // 120 Hz

    @Test
    fun steppedReadingsComeOutEven() {
        val clock = LyricsClock()
        var real = 10_000.0
        var now = 1_000_000_000L
        val shown = mutableListOf<Long>()
        repeat(600) { i ->
            real += frame / 1_000_000.0
            now += frame
            // The player reports in 100 ms steps (as BitChord's output does on Bluetooth).
            val reported = (real / 100).toLong() * 100
            shown += clock.next(reported, playing = true, nowNanos = now)
        }
        val steps = shown.zipWithNext { a, b -> b - a }.drop(60)
        // Never backwards, never a jump: every frame moves forward by about a frame's time.
        assertTrue("a step went backwards: $steps", steps.all { it >= 0 })
        assertTrue("a frame jumped: ${steps.max()}", steps.max() <= 14)
        // And it stays with the song.
        assertTrue(kotlin.math.abs(shown.last() - real) < 120)
    }

    @Test
    fun aSeekJumpsAtOnce() {
        val clock = LyricsClock()
        var now = 1_000_000_000L
        clock.next(5_000, true, now)
        now += frame
        assertEquals(60_000L, clock.next(60_000, true, now))
    }

    @Test
    fun callersInOneFrameShareTheAnswer() {
        val clock = LyricsClock()
        val a = clock.next(1_000, true, 1_000_000_000L)
        clock.next(1_000, true, 1_000_000_000L + frame)
        val b = clock.next(1_200, true, 1_000_000_000L + frame + 1_000_000L)
        val c = clock.next(1_200, true, 1_000_000_000L + frame + 2_000_000L)
        assertEquals(b, c)
        assertTrue(b >= a)
    }
}

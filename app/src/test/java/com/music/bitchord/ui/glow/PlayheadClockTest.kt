package com.music.bitchord.ui.glow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlayheadClockTest {
    private val frame = 8_333_333L // 120 Hz
    private val frameMs = frame / 1_000_000.0

    private fun run(frames: Int, report: (real: Double, i: Int) -> Long): Pair<List<Long>, Double> {
        val clock = PlayheadClock()
        var real = 10_000.0
        var now = 1_000_000_000L
        val shown = mutableListOf<Long>()
        repeat(frames) { i ->
            real += frameMs
            now += frame
            shown += clock.next(report(real, i), playing = true, seeks = 0, nowNanos = now)
        }
        return shown to real
    }

    private fun assertEven(shown: List<Long>, real: Double, label: String) {
        val steps = shown.zipWithNext { a, b -> b - a }.drop(120)
        assertTrue("$label: a frame stalled or went back: ${steps.min()}", steps.min() >= 7)
        assertTrue("$label: a frame leapt: ${steps.max()}", steps.max() <= 10)
        assertTrue("$label: drifted from the song by ${shown.last() - real}", kotlin.math.abs(shown.last() - real) < 60)
    }

    @Test
    fun jitteryReadingsComeOutEven() {
        val random = Random(7)
        val (shown, real) = run(1_200) { r, _ -> (r + random.nextInt(-20, 21)).toLong() }
        assertEven(shown, real, "jitter")
    }

    @Test
    fun steppedReadingsComeOutEven() {
        val (shown, real) = run(1_200) { r, _ -> (r / 100).toLong() * 100 }
        assertEven(shown, real, "steps")
    }

    @Test
    fun coarseJumpyReadingsNeverGoBack() {
        // Readings that lurch ±400 ms (a session correction) without any seek.
        val random = Random(3)
        val (shown, _) = run(2_400) { r, i -> (r + if (i % 60 == 0) random.nextInt(-400, 401) else 0).toLong() }
        assertTrue(shown.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun aSeekJumpsAtOnceEitherWay() {
        val clock = PlayheadClock()
        clock.next(5_000, true, seeks = 0, nowNanos = 1_000_000_000L)
        assertEquals(60_000L, clock.next(60_000, true, seeks = 1, nowNanos = 1_000_000_000L + frame))
        assertEquals(2_000L, clock.next(2_000, true, seeks = 2, nowNanos = 1_000_000_000L + 2 * frame))
    }

    @Test
    fun aStallWaitsInsteadOfGoingBack() {
        val clock = PlayheadClock()
        var now = 1_000_000_000L
        clock.next(10_000, true, 0, now)
        repeat(120) { now += frame; clock.next(10_000L + (it + 1) * 8, true, 0, now) }
        val before = clock.current
        // The output reports 1 s behind for a moment.
        now += frame
        assertTrue(clock.next(before - 1_000, true, 0, now) >= before)
    }

    @Test
    fun pausingDoesNotStepBack() {
        val clock = PlayheadClock()
        clock.next(5_000, true, 0, 1_000_000_000L)
        val shown = clock.next(5_100, true, 0, 1_000_000_000L + 100_000_000L)
        assertEquals(shown, clock.next(shown - 30, false, 0, 1_000_000_000L + 110_000_000L))
        assertEquals(4_000L, clock.next(4_000, false, 1, 1_000_000_000L + 120_000_000L))
    }

    @Test
    fun aLastingLagIsClosedQuickly() {
        // After ~2 s the player's position settles 300 ms further on (output timing after a
        // start): the lyrics must not stay late while the rate slowly closes the gap.
        val (shown, real) = run(480) { r, i -> (r + if (i >= 240) 300 else 0).toLong() }
        // 2 s after the step the clock is with the player (the gentle rate alone took ~5 s)...
        assertTrue("still ${real + 300 - shown.last()} ms late", kotlin.math.abs(real + 300 - shown.last()) < 30)
        // ...and got there without a jump: no frame more than 25 % longer than real time.
        val steps = shown.zipWithNext { a, b -> b - a }.drop(120)
        assertTrue("a frame leapt ${steps.max()} ms", steps.max() <= 11)
        assertTrue(steps.min() >= 0)
    }

    @Test
    fun jitterAndStepsNeverTriggerACatchUpLeap() {
        // Bluetooth-like: 40 ms steps plus ±25 ms jitter for 20 s. Never a visible leap.
        val random = Random(11)
        val (shown, real) = run(2_400) { r, _ -> ((r / 40).toLong() * 40 + random.nextInt(-25, 26)) }
        assertEven(shown, real - 20, "bt")
    }
}

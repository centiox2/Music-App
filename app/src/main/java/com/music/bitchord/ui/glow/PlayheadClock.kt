package com.music.bitchord.ui.glow

import kotlin.math.abs

/**
 * The smoothed playhead the seek bar and its time labels show. The lyrics read the player's
 * position directly instead ([GlowState.livePositionMs]): their view smooths it itself, and
 * feeding it this clock left the words trailing the music.
 *
 * The player's own position is not even frame to frame. It is the audio output's position, which
 * BitChord's output (and Bluetooth) advance in buffer-sized steps, and the MediaController's
 * estimate is corrected every time the session reports. Shown directly, it made the seek bar
 * appear to speed up and slow down and made the lyric words fill unevenly.
 *
 * This clock runs at the playback speed and steers its *rate*, never its position: a small
 * correction (at most ±[MAX_CORRECTION]) proportional to how far it is from the player closes a
 * gap over about [TIME_CONSTANT_MS] without a visible change of pace. A lag of more than
 * [CATCH_UP_MS] that lasts [CATCH_UP_AFTER_NANOS] is a real one (wobble doesn't last): the clock
 * then runs up to [CATCH_UP_CORRECTION] fast until it is within [CAUGHT_UP_MS], closing a few
 * hundred ms in about a second. The gentle rate alone took several seconds and left the lyrics
 * late; snapping to the player closed it at once but showed as a jump.
 *
 * It only ever moves backwards for a real jump: a seek, a skip or a repeat, which the player
 * announces and the caller passes in as [seeks]. Without one, a reading far behind (the output
 * stalled) makes the clock wait for the song, and a reading far ahead makes it jump forward. The
 * previous lyrics clock re-anchored on any large difference, after a slow frame, and on every
 * pause, and each of those could step the words back and then forward again.
 */
class PlayheadClock {
    private var shown = Long.MIN_VALUE
    private var exact = 0.0
    private var lastNanos = 0L
    private var wasPlaying = false
    private var lastSeeks = Int.MIN_VALUE
    /** When the clock first fell [CATCH_UP_MS] behind the player without catching up since. */
    private var behindSince = Long.MIN_VALUE
    /** Running fast to close a lasting lag. */
    private var catchingUp = false

    /**
     * Called once per computed frame with (time ns, player's reading, shown value, catching up,
     * playing), for measuring on a device; null (the default) costs nothing.
     */
    var trace: ((Long, Long, Long, Boolean, Boolean) -> Unit)? = null

    /** The last value [next] returned (0 before the first call). */
    val current: Long get() = if (shown == Long.MIN_VALUE) 0L else shown

    fun next(
        reported: Long,
        playing: Boolean,
        seeks: Int,
        nowNanos: Long = System.nanoTime(),
        speed: Float = 1f,
    ): Long {
        val reading = reported.coerceAtLeast(0L)
        // Several readers ask within the same frame; they all get the same answer.
        if (shown != Long.MIN_VALUE && seeks == lastSeeks && playing == wasPlaying &&
            nowNanos - lastNanos in 0 until SAME_FRAME_NANOS
        ) {
            return shown
        }
        val elapsed = ((nowNanos - lastNanos) / 1_000_000.0).coerceAtLeast(0.0)
        when {
            // First reading, or the player jumped on purpose: go straight there, either way.
            shown == Long.MIN_VALUE || seeks != lastSeeks -> anchor(reading)
            // Nobody asked for a while (the screen was hidden): nothing on screen to keep smooth.
            elapsed > IDLE_MS -> anchor(reading)
            !playing -> {
                // Paused or buffering: stand still. Catch up if the player is ahead; if the clock
                // ran a little past it, wait there rather than step back.
                if (reading > shown) anchor(reading)
                exact = shown.toDouble()
            }
            // The first frame of playing again: no time has run on this clock yet.
            !wasPlaying -> Unit
            else -> {
                val error = reading - exact
                if (error <= CATCH_UP_MS) behindSince = Long.MIN_VALUE
                else if (behindSince == Long.MIN_VALUE) behindSince = nowNanos
                // Behind for longer than the player's own position wobbles: a real lag (the
                // output's timing settled after a start or resume, a slow stretch).
                if (behindSince != Long.MIN_VALUE && nowNanos - behindSince >= CATCH_UP_AFTER_NANOS) catchingUp = true
                if (error < CAUGHT_UP_MS) catchingUp = false
                when {
                    error > JUMP_MS -> exact = reading.toDouble()
                    catchingUp -> {
                        val correction = (error / CATCH_UP_TIME_CONSTANT_MS).coerceIn(MAX_CORRECTION, CATCH_UP_CORRECTION)
                        exact += elapsed * speed * (1.0 + correction)
                    }
                    // Far behind with no seek: the output stalled. Wait for it.
                    error < -JUMP_MS && error > -LOST_MS -> Unit
                    // Very far behind: an unannounced jump back (a loop wrapping, a restart).
                    error <= -LOST_MS -> anchor(reading)
                    else -> {
                        val correction = (error / TIME_CONSTANT_MS).coerceIn(-MAX_CORRECTION, MAX_CORRECTION)
                        exact += elapsed * speed * (1.0 + correction)
                    }
                }
                if (shown != Long.MIN_VALUE) shown = maxOf(shown, exact.toLong())
            }
        }
        lastNanos = nowNanos
        wasPlaying = playing
        lastSeeks = seeks
        trace?.invoke(nowNanos, reading, shown, catchingUp, playing)
        return shown
    }

    private fun anchor(reading: Long) {
        behindSince = Long.MIN_VALUE
        catchingUp = false
        exact = reading.toDouble()
        shown = reading
    }

    private companion object {
        /** Further ahead than this is a jump forward, not drift. */
        const val JUMP_MS = 700L
        /** Behind the player by more than this ... */
        const val CATCH_UP_MS = 120L
        /** ... for this long, and the clock catches up quickly instead of over seconds. */
        const val CATCH_UP_AFTER_NANOS = 250_000_000L
        /** The fastest it runs while catching up: smooth, unlike a jump. */
        const val CATCH_UP_CORRECTION = 0.25
        const val CATCH_UP_TIME_CONSTANT_MS = 400.0
        /** Catching up ends this close to the player; the gentle rate takes over. */
        const val CAUGHT_UP_MS = 25L
        /** Further behind than this, with no seek announced, is treated as a jump back. */
        const val LOST_MS = 3_000L
        /** How quickly a gap closes: 300 ms behind runs ~8 % fast for a while. */
        const val TIME_CONSTANT_MS = 1_000.0
        /** The most the rate is ever changed by, so the change is never visible. */
        const val MAX_CORRECTION = 0.08
        /** No reading for this long: start again from the player. */
        const val IDLE_MS = 1_000.0
        const val SAME_FRAME_NANOS = 4_000_000L
    }
}

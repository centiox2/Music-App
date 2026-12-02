package com.metrolist.shared.ui.playback

import androidx.compose.runtime.staticCompositionLocalOf

/** What Metrolist's lyrics editor asks of the player: where it is, to stamp a line. */
fun interface PlaybackController {
    fun currentPositionMs(): Long
}

val LocalPlaybackController = staticCompositionLocalOf<PlaybackController> { PlaybackController { 0L } }

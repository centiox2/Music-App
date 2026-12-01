package com.metrolist.shared.youtube.playback

import android.util.Log

enum class PlaybackEventKind { PLAYER, NETWORK, LYRICS, OTHER }

/** Metrolist's playback event log, written to logcat (tag Sonder) so it shows in Settings → Logs. */
object PlaybackEventLog {
    private fun line(kind: PlaybackEventKind, message: String, videoId: String?, details: Map<String, String>) =
        buildString {
            append("lyrics[").append(kind.name.lowercase()).append("] ").append(message)
            videoId?.let { append(" id=").append(it) }
            if (details.isNotEmpty()) append(' ').append(details.entries.joinToString(" ") { "${it.key}=${it.value}" })
        }

    fun debug(kind: PlaybackEventKind, message: String, videoId: String? = null, details: Map<String, String> = emptyMap()) {
        Log.d("Sonder", line(kind, message, videoId, details))
    }

    fun info(kind: PlaybackEventKind, message: String, videoId: String? = null, details: Map<String, String> = emptyMap()) {
        Log.i("Sonder", line(kind, message, videoId, details))
    }
}

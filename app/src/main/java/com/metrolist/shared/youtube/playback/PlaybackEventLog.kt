package com.metrolist.shared.youtube.playback

import android.util.Log

enum class PlaybackEventKind { PLAYER, NETWORK, LYRICS, OTHER }

/** Metrolist's playback event log, written to logcat (tag Sonder) so it shows in Settings → Logs. */
object PlaybackEventLog {
    private fun line(
        kind: PlaybackEventKind,
        message: String,
        videoId: String?,
        clientName: String?,
        details: Map<String, String>,
    ) = buildString {
        append("metrolist[").append(kind.name.lowercase()).append("] ").append(message)
        videoId?.let { append(" id=").append(it) }
        clientName?.let { append(" client=").append(it) }
        if (details.isNotEmpty()) append(' ').append(details.entries.joinToString(" ") { "${it.key}=${it.value}" })
    }

    fun debug(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        clientName: String? = null,
        profileId: String? = null,
        details: Map<String, String> = emptyMap(),
    ) {
        Log.d("Sonder", line(kind, message, videoId, clientName, details))
    }

    fun info(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        clientName: String? = null,
        profileId: String? = null,
        details: Map<String, String> = emptyMap(),
    ) {
        Log.i("Sonder", line(kind, message, videoId, clientName, details))
    }

    fun warn(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        clientName: String? = null,
        profileId: String? = null,
        details: Map<String, String> = emptyMap(),
        error: Throwable? = null,
    ) {
        Log.w("Sonder", line(kind, message, videoId, clientName, details), error)
    }

    fun error(
        kind: PlaybackEventKind,
        message: String,
        videoId: String? = null,
        clientName: String? = null,
        profileId: String? = null,
        details: Map<String, String> = emptyMap(),
        error: Throwable? = null,
    ) {
        Log.e("Sonder", line(kind, message, videoId, clientName, details), error)
    }

    /** The (tag, message, error) form Metrolist's romanizer uses. */
    fun error(kind: PlaybackEventKind, tag: String, message: String, error: Throwable?) {
        Log.e("Sonder", line(kind, "$tag: $message", null, null, emptyMap()), error)
    }
}

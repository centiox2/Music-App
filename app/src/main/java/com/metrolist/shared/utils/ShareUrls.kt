package com.metrolist.shared.utils

/** Metrolist's share links, trimmed to what the ported lyrics code uses. */
object ShareUrls {
    fun song(videoId: String, startSeconds: Long? = null): String =
        "https://music.youtube.com/watch?v=$videoId" + (startSeconds?.let { "&t=${it.coerceAtLeast(0)}s" } ?: "")
}

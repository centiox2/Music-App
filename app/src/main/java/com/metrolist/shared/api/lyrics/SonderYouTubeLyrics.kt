package com.metrolist.shared.api.lyrics

import com.music.bitchord.data.lyrics.YouTubeMusicLyrics
import com.music.bitchord.data.lyrics.YouTubeTranscriptLyrics
import com.music.bitchord.ui.glow.lyrics.toMetrolistText

/**
 * Metrolist's two YouTube sources (the lyrics tab and the captions), answered by Sonder's
 * YouTube Music client and written out in the LRC Metrolist's parser reads.
 */
internal object SonderYouTubeLyrics {
    suspend fun lyrics(videoId: String): String? =
        YouTubeMusicLyrics.lyrics(videoId)?.takeIf { it.isNotEmpty() }?.let { lines ->
            if (lines.any { it.timeMs > 0 }) lines.toMetrolistText() else lines.joinToString("\n") { it.text }
        }

    suspend fun captions(videoId: String): String? =
        YouTubeTranscriptLyrics.lyrics(videoId)?.takeIf { lines -> lines.any { it.timeMs > 0 } }?.toMetrolistText()
}

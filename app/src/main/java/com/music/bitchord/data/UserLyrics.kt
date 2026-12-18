package com.music.bitchord.data

import android.content.Context
import java.io.File

/**
 * Lyrics the user has corrected by hand, one LRC file per track. Read before
 * any provider is asked, so an edit sticks to its song (Metrolist keeps its
 * edits in its database the same way).
 */
object UserLyrics {
    private fun dir(context: Context) = File(context.filesDir, "lyrics_edits").apply { mkdirs() }

    private fun file(context: Context, videoId: String) =
        File(dir(context), videoId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".lrc")

    fun has(context: Context, videoId: String) = file(context, videoId).exists()

    /** The edit as typed (LRC, rich-sync LRC or plain text), for Metrolist's parser. */
    fun getText(context: Context, videoId: String): String? =
        file(context, videoId).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }

    fun save(context: Context, videoId: String, text: String) {
        file(context, videoId).writeTextAtomically(text)
    }

    fun remove(context: Context, videoId: String) {
        file(context, videoId).delete()
    }
}

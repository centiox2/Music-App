package com.music.bitchord.data

import androidx.core.net.toUri
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import com.music.bitchord.download.Downloads
import java.io.File

/**
 * Serves a downloaded song's saved cover in place of its online address.
 *
 * A download saves its cover in the app's own storage, but pages that list the song from
 * YouTube (a playlist, the queue, search, the player) still ask for the online picture, so
 * offline those covers were blank and online they were downloaded again. The saved copy is
 * 1200px, so it serves small and large requests alike; a missing file falls through to the
 * network as before.
 *
 * Coil runs interceptors on the thread that made the request — the main thread for anything
 * Compose draws — so nothing here touches the disk: [Downloads.savedArtworkFor] is a map
 * lookup, and a saved file that has gone missing shows up as the file request's error, which
 * falls back to the network.
 */
class DownloadedArtwork : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = requestUrl(request.data) ?: return chain.proceed()
        val local = Downloads.savedArtworkFor(url) ?: return chain.proceed()
        val data: Any = localData(local) ?: return chain.proceed()
        val result = chain.withRequest(request.newBuilder().data(data).build()).proceed()
        return if (result is ErrorResult) chain.proceed() else result
    }

    internal companion object {
        /** The online address a request is for, whether it was given as a string or a Uri. */
        fun requestUrl(data: Any?): String? = when (data) {
            is String -> data
            is android.net.Uri -> data.toString()
            is coil3.Uri -> data.toString()
            else -> null
        }?.takeIf { it.startsWith("http") }

        fun localData(local: String): Any? = when {
            local.startsWith("file:") -> local.toUri().path?.let(::File)
            local.startsWith("content:") -> local.toUri()
            else -> null
        }
    }
}

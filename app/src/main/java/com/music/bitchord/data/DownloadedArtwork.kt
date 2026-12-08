package com.music.bitchord.data

import androidx.core.net.toUri
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import com.music.bitchord.download.Downloads
import java.io.File

/**
 * Serves a downloaded song's saved cover in place of its online address.
 *
 * A download saves its cover next to the audio, but pages that list the song from YouTube (a
 * playlist, the queue, search, the player) still ask for the online picture, so offline those
 * covers were blank and online they were downloaded again. The saved copy is 1200px, so it serves
 * small and large requests alike; a missing file falls through to the network as before.
 */
class DownloadedArtwork : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed()
        val local = Downloads.savedArtworkFor(url) ?: return chain.proceed()
        val file = local.toUri().path?.let(::File)?.takeIf { local.startsWith("file:") && it.isFile }
        val data: Any = file ?: local.takeIf { it.startsWith("content:") }?.toUri() ?: return chain.proceed()
        val result = chain.withRequest(request.newBuilder().data(data).build()).proceed()
        return if (result is coil3.request.ErrorResult) chain.proceed() else result
    }
}

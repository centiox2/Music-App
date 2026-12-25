package com.music.bitchord.data

import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.music.bitchord.data.model.artworkAt

/**
 * When a cover can't be fetched, the same cover at another size from the image cache.
 *
 * Each size of a cover is its own cache entry: a list row caches the 160px copy, the player the
 * 1080px one, the liquid background the 200px one. Offline, the player then showed nothing for
 * a song whose cover every list had just drawn. Only the cache is asked here (never the
 * network), and only after the real request has failed, so online loading is unchanged.
 */
class OfflineArtworkFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        if (result !is ErrorResult) return result
        val url = DownloadedArtwork.requestUrl(chain.request.data) ?: return result
        for (sibling in cachedSiblings(url)) {
            val cached = chain.withRequest(
                chain.request.newBuilder()
                    .data(sibling)
                    .networkCachePolicy(CachePolicy.DISABLED)
                    .build(),
            ).proceed()
            if (cached is SuccessResult) return cached
        }
        return result
    }

    internal companion object {
        /** Every size the app asks covers at (rows, cards, headers, player, notification…). */
        val SIZES = listOf(1200, 1080, 720, 544, 480, 360, 240, 200, 160)

        /** YouTube's video thumbnails, largest first. */
        private val RENDITIONS = listOf("maxresdefault", "hq720", "sddefault", "hqdefault", "mqdefault")
        private val YT_VIDEO = Regex("""^(https?://[^/]*(?:ytimg\.com|img\.youtube\.com))/(vi(?:_webp)?)/([A-Za-z0-9_-]+)/[^/?#]+""")

        /** The other addresses the same cover could be cached under, best first; never [url] itself. */
        fun cachedSiblings(url: String): List<String> {
            val yt = YT_VIDEO.find(url)
            val out = if (yt != null) {
                val (host, path, id) = yt.destructured
                val ext = if (path == "vi_webp") "webp" else "jpg"
                RENDITIONS.map { "$host/$path/$id/$it.$ext" }
            } else {
                val host = url.substringAfter("://").substringBefore('/').lowercase()
                if (!host.endsWith("googleusercontent.com") && !host.endsWith("ggpht.com")) return emptyList()
                SIZES.mapNotNull { url.artworkAt(it) }
            }
            return out.distinct().filter { it != url }
        }
    }
}

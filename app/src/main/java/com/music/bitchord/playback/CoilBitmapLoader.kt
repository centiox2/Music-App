package com.music.bitchord.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.music.bitchord.data.Connectivity
import com.music.bitchord.ui.glow.artCandidates
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * Artwork for the notification, lock screen and car, through the app's own image cache.
 *
 * Media3's default loader fetched every cover from the internet, so offline the notification
 * had none, even for a song whose cover the app was showing (the owner's log: ~200 failed
 * loads). This asks Coil, and when the network can't answer, looks in Coil's cache for the
 * same cover at the sizes the app itself shows it at.
 */
@UnstableApi
class CoilBitmapLoader(context: Context) : BitmapLoader {
    private val app = context.applicationContext

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        scope.launch {
            val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
            if (bitmap != null) future.set(bitmap) else future.setException(IllegalArgumentException("Couldn't decode artwork"))
        }
        return future
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        val url = uri.toString()
        scope.launch {
            // The notification and the media session each ask for the cover on every update,
            // about every second and a half while playing. Offline, every one of those walked
            // the network and the cache again for a cover that wasn't there (the session 11 log:
            // 378 failures, ~140 for one cover). A cover that couldn't be found is answered at
            // once until the phone is back online, or for a minute when it failed online.
            if (recentlyMissing(url)) {
                future.setException(IllegalStateException("No artwork for $uri"))
                return@launch
            }
            // Both ask within a millisecond of each other: one lookup answers both.
            val running = inFlight.computeIfAbsent(url) {
                scope.async(start = CoroutineStart.LAZY) { find(app, url) }
                    .also { lookup -> lookup.invokeOnCompletion { inFlight.remove(url, lookup) } }
            }
            running.start()
            val bitmap = runCatching { running.await() }.getOrNull()
            if (bitmap != null) {
                missing.remove(url)
                future.set(bitmap)
            } else {
                missing[url] = Miss(SystemClock.elapsedRealtime(), Connectivity.online.value)
                future.setException(IllegalStateException("No artwork for $uri"))
            }
        }
        return future
    }

    private class Miss(val at: Long, val online: Boolean)

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val inFlight = ConcurrentHashMap<String, Deferred<Bitmap?>>()
        private val missing = ConcurrentHashMap<String, Miss>()
        private const val RETRY_ONLINE_MS = 60_000L
        private const val MAX_MISSES = 200

        private fun recentlyMissing(url: String): Boolean {
            val miss = missing[url] ?: return false
            val online = Connectivity.online.value
            val stillMissing = if (miss.online) {
                SystemClock.elapsedRealtime() - miss.at < RETRY_ONLINE_MS
            } else {
                // Missed offline: nothing can have arrived until the connection is back.
                !online
            }
            if (!stillMissing) missing.remove(url)
            if (missing.size > MAX_MISSES) missing.clear()
            return stillMissing
        }

        private suspend fun load(context: Context, data: String, network: Boolean, keepInMemory: Boolean = true): Bitmap? {
            val request = ImageRequest.Builder(context)
                .data(data)
                .allowHardware(false)
                .apply { if (com.music.bitchord.ui.glow.youTubeVideoId(data) != null) transformations(com.music.bitchord.ui.glow.VideoSquareCrop) }
                .networkCachePolicy(if (network) CachePolicy.ENABLED else CachePolicy.DISABLED)
                .apply { if (!keepInMemory) memoryCachePolicy(CachePolicy.DISABLED) }
                .build()
            return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        }

        private suspend fun find(context: Context, url: String): Bitmap? {
            // A video's own frame list first, best first, so the notification gets the same
            // sharp square as the player rather than whatever size the metadata named.
            val video = com.music.bitchord.ui.glow.youTubeVideoId(url) != null
            val online = Connectivity.online.value
            return (if (video && online) artCandidates(url, 1080).firstNotNullOfOrNull { load(context, it, network = true) } else null)
                ?: (if (online) load(context, url, network = true) else null)
                ?: (artCandidates(url, 1080) + artCandidates(url, 544) + artCandidates(url, 180) + url)
                    .distinct()
                    .firstNotNullOfOrNull { load(context, it, network = false) }
        }

        /**
         * Fetches the covers of songs about to play into the image cache on disk, while there is
         * a connection, so the notification and lock screen still have them later offline.
         *
         * A song read ahead is cached for offline play, but its cover only reached the image
         * cache if a screen happened to show it. Played later without a connection, its audio
         * was there and its cover wasn't. Asked for exactly as [loadBitmap] asks, so the cache
         * holds what the notification will look for. Kept out of the memory cache: nothing is
         * showing these yet.
         */
        fun warm(context: Context, artworkUrls: List<String>) {
            if (!Connectivity.online.value) return
            val app = context.applicationContext
            scope.launch {
                for (url in artworkUrls.distinct()) {
                    val video = com.music.bitchord.ui.glow.youTubeVideoId(url) != null
                    val found = (if (video) artCandidates(url, 1080).firstNotNullOfOrNull { load(app, it, network = true, keepInMemory = false) } else null)
                        ?: load(app, url, network = true, keepInMemory = false)
                    if (found != null) missing.remove(url)
                }
            }
        }
    }
}

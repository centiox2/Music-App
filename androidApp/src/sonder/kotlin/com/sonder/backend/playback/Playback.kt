package com.sonder.backend.playback

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.android.listentogether.AndroidListenTogetherManager
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.android.playback.SongDownloadManager
import com.metrolist.shared.settings.Settings
import com.sonder.backend.download.DownloadTarget
import com.sonder.backend.download.Downloads
import com.sonder.backend.model.DetailPage
import com.sonder.backend.model.PlaybackSourceType
import com.sonder.backend.model.Song
import com.sonder.backend.model.UiState
import com.sonder.backend.toSong
import com.sonder.backend.toSongItem
import com.sonder.backend.toSongItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.mp.KoinPlatform

/** Where a queue came from, shown above Now Playing. */
data class QueueSource(
    val title: String,
    val type: PlaybackSourceType,
    val id: String? = null,
)

/** The playhead, kept out of [PlayerState] so ticking it doesn't recompose everything that reads the player. */
@Stable
class PlaybackPosition {
    var positionMs by mutableLongStateOf(0L)
        private set

    var sampledAtNanos by mutableLongStateOf(0L)
        private set

    var seeks by mutableIntStateOf(0)

    var advancing by mutableStateOf(true)

    fun report(positionMs: Long, sampledAtNanos: Long = System.nanoTime()) {
        this.positionMs = positionMs
        this.sampledAtNanos = sampledAtNanos
    }
}

/** Snapshot of playback state, read from Metrolist's [PlayerConnection]. */
data class PlayerState(
    val song: Song? = null,
    val isPlaying: Boolean = false,
    val position: PlaybackPosition = PlaybackPosition(),
    val durationMs: Long = 0L,
    val error: String? = null,
    val isLoading: Boolean = false,
    /** Media3's REPEAT_MODE_* values, as Metrolist stores them. */
    val repeatMode: Int = 0,
    val queue: List<Song> = emptyList(),
    val queueIndex: Int = 0,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val isQualityUpgraded: Boolean = false,
)

/** The media id of what's loaded, which is all the UI ever reads off a media item. */
data class CurrentItem(val mediaId: String)

/**
 * The transport controls the Cover Glow screens call, in Media3's words, over
 * Metrolist's [PlayerConnection]. Kept as a thin class rather than Media3's
 * MediaController because Metrolist binds its service directly and keeps its
 * own queue model; going around it would desynchronise Listen Together,
 * crossfade and the persisted queue.
 */
class MediaController(val connection: PlayerConnection) {
    val isPlaying: Boolean get() = connection.isPlaying.value
    val currentPosition: Long get() = connection.currentPosition.value
    val currentMediaItem: CurrentItem? get() = connection.currentSong.value?.let { CurrentItem(it.id) }

    /** Media3's REPEAT_MODE_* value. */
    var repeatMode: Int
        get() = connection.repeatMode.value
        set(value) = connection.setRepeatMode(value)

    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    fun seekToNext() = connection.skipToNext()

    fun seekToPrevious() = connection.skipToPrevious()

    fun play() {
        if (!connection.isPlaying.value) connection.togglePlayPause()
    }

    fun pause() {
        if (connection.isPlaying.value) connection.togglePlayPause()
    }

    /** Metrolist recovers a failed item itself; asking again is a play. */
    fun prepare() = Unit

    fun stop() = connection.stop()

    fun clearMediaItems() = Unit

    fun toggleShuffle() = connection.toggleShuffle()

    /** Metrolist's nearest switch: keep loading related tracks when the queue runs out. */
    fun toggleAutoplay() {
        Settings.shared.autoLoadMore = !Settings.shared.autoLoadMore
    }
}

@Composable
fun rememberMediaController(): MediaController? {
    val connection = koinInject<PlayerConnection>()
    LaunchedEffect(connection) { connection.ensureConnected() }
    return remember(connection) { MediaController(connection) }
}

@Composable
fun rememberPlayerState(controller: MediaController?): PlayerState {
    val connection = controller?.connection ?: return PlayerState()
    val position = remember(connection) { PlaybackPosition() }
    val song by connection.currentSong.collectAsStateWithLifecycle()
    val playing by connection.isPlaying.collectAsStateWithLifecycle()
    val duration by connection.duration.collectAsStateWithLifecycle()
    val repeat by connection.repeatMode.collectAsStateWithLifecycle()
    val queue by connection.queueSongs.collectAsStateWithLifecycle()
    val index by connection.currentMediaItemIndex.collectAsStateWithLifecycle()
    val loading by connection.isPlaybackLoading.collectAsStateWithLifecycle()
    val error by connection.loadError.collectAsStateWithLifecycle()
    val canPrevious by connection.canSkipPrevious.collectAsStateWithLifecycle()
    val canNext by connection.canSkipNext.collectAsStateWithLifecycle()
    LaunchedEffect(connection) {
        connection.currentPosition.collect { position.report(it) }
    }
    val mappedSong = remember(song) { song?.toSong() }
    val mappedQueue = remember(queue) { queue.map { it.toSong() } }
    return PlayerState(
        song = mappedSong,
        isPlaying = playing,
        position = position.also { it.advancing = playing },
        durationMs = duration.coerceAtLeast(0L),
        error = error,
        isLoading = loading,
        repeatMode = repeat,
        queue = mappedQueue,
        queueIndex = index.coerceAtLeast(0),
        hasPrevious = canPrevious,
        hasNext = canNext,
    )
}

/**
 * BitChord's play / queue / radio / download verbs, which the Cover Glow
 * screens call, carried out by Metrolist's [PlayerConnection] and
 * [SongDownloadManager].
 */
class PlaybackActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val controller: () -> MediaController?,
    private val currentQueue: () -> List<Song>,
    private val notify: (String) -> Unit,
) {
    private val connection: PlayerConnection? get() = controller()?.connection
    private val downloads: SongDownloadManager? get() = KoinPlatform.getKoinOrNull()?.getOrNull()

    /**
     * Whether this phone is a Listen Together guest whose host has locked playback. (Metrolist's
     * isQueueLocked is only the queue's reorder lock, on by default, so it can't stand in here.)
     */
    fun refusedByHost(): Boolean = AndroidListenTogetherManager.isGuestPlaybackLocked

    fun togglePlayPause() {
        connection?.togglePlayPause()
    }

    fun playFrom(
        allSongs: List<Song>,
        allIndex: Int,
        source: QueueSource,
        boundedContext: Boolean = false,
        continuationToken: String? = null,
    ) {
        if (allSongs.isEmpty()) return
        connection?.playQueue(
            songs = allSongs.toSongItems(),
            startIndex = allIndex.coerceIn(0, allSongs.lastIndex),
            queueTitle = source.title,
            finite = boundedContext,
        )
    }

    fun shuffle(songs: List<Song>, source: QueueSource, boundedContext: Boolean = false) {
        if (songs.isEmpty()) return
        connection?.shuffleQueue(songs.toSongItems(), queueTitle = source.title, finite = boundedContext)
    }

    fun playDetail(
        page: DetailPage,
        songs: List<Song>,
        index: Int,
        takePlaybackContext: (String) -> DetailPage?,
        shuffle: Boolean = false,
    ) {
        val latest = (takePlaybackContext(page.browseId)?.songs as? UiState.Success)?.data
        val queue = latest?.takeIf { it.size >= songs.size } ?: songs
        if (queue.isEmpty()) return
        val start = songs.getOrNull(index)?.let { tapped -> queue.indexOfFirst { it.videoId == tapped.videoId } }
            ?.takeIf { it >= 0 } ?: index
        val items = queue.toSongItems()
        if (shuffle) {
            connection?.shuffleQueue(items, queueTitle = page.title, finite = true)
        } else {
            connection?.playQueue(items, startIndex = start.coerceIn(0, items.lastIndex), queueTitle = page.title, finite = true)
        }
    }

    fun playRadio(song: Song, source: QueueSource) {
        connection?.startRadio(song.toSongItem())
    }

    fun startRadio(song: Song) {
        connection?.startRadio(song.toSongItem())
    }

    fun queueSongs(songs: List<Song>, next: Boolean) {
        if (songs.isEmpty()) return
        connection?.addToQueue(songs.toSongItems(), playNext = next)
        notify(if (next) "Playing next" else "Added to queue")
    }

    fun playNext(song: Song) = queueSongs(listOf(song), next = true)

    fun addToQueue(song: Song) = queueSongs(listOf(song), next = false)

    fun download(requested: List<Song>, from: DownloadTarget? = null): Boolean {
        val manager = downloads ?: return false
        if (requested.isEmpty()) return false
        from?.let { Downloads.recordCollection(it, requested) }
        scope.launch {
            val added = manager.downloadAll(requested.toSongItems())
            if (added > 0) notify(if (added == 1) "Downloading" else "Downloading $added songs")
        }
        return true
    }

    fun removeDownload(videoId: String) {
        val manager = downloads ?: return
        val item = currentQueue().firstOrNull { it.videoId == videoId }?.toSongItem()
            ?: com.sonder.backend.SongItems[videoId] ?: return
        scope.launch { manager.removeDownload(item) }
    }

    fun moveQueueItem(from: Int, to: Int) {
        connection?.moveQueueItem(from, to)
    }

    fun skipToQueueIndex(index: Int) {
        connection?.skipToQueueItem(index)
    }

    fun removeQueueItem(index: Int) {
        connection?.removeQueueItems(setOf(index))
    }

    fun clearUpcoming() {
        val c = connection ?: return
        val current = c.currentMediaItemIndex.value
        val upcoming = (current + 1 until c.queueSongs.value.size).toSet()
        if (upcoming.isNotEmpty()) c.removeQueueItems(upcoming)
    }

    /** Song ⇄ music-video switching is Metrolist's video mode, offered from its own player toggle. */
    fun switchVersion(song: Song, toVideo: Boolean) {
        notify(if (toVideo) "Video mode isn't available yet" else "Already playing the song")
    }
}

/**
 * BitChord loaded long albums and playlists into the player a window at a
 * time and listed the rest of the context separately in Up next. Metrolist
 * queues the whole collection, so there is never a separate context to show.
 */
data class BoundedRequest(val source: QueueSource)

data class BoundedSnapshot(val request: BoundedRequest, val songs: List<Song>, val continuationToken: String? = null)

object BoundedContextRequests {
    val snapshot: kotlinx.coroutines.flow.StateFlow<BoundedSnapshot?> = kotlinx.coroutines.flow.MutableStateFlow(null)
}

/** One entry of a playlist, told apart from a repeat of the same song by its playlist slot. */
fun Song.contextEntryKey(): String = setVideoId?.let { "$videoId#$it" } ?: videoId

package com.sonder.backend.download

import android.content.Context
import com.metrolist.android.playback.DownloadQueueState
import com.metrolist.android.playback.SongDownloadManager
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.toSongItem
import com.sonder.backend.model.Song
import com.sonder.backend.toSong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koin.mp.KoinPlatform

/** What an album or playlist download is filed under, so its page can show it as downloaded. */
data class DownloadTarget(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val playlist: Boolean = false,
)

/** A downloaded album or playlist, with its tracks in page order. */
@Serializable
data class SavedCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val playlist: Boolean = false,
    val videoIds: List<String> = emptyList(),
)

sealed interface DownloadState {
    data object Queued : DownloadState

    data class Running(val fraction: Float) : DownloadState
}

sealed interface DownloadProgress {
    data object Queued : DownloadProgress

    data class Running(val fraction: Float) : DownloadProgress

    data object Done : DownloadProgress

    data class Failed(val reason: String) : DownloadProgress

    val settled: Boolean get() = this is Done || this is Failed
}

/** The downloads page's list: what was asked for this session and how far each got. */
object DownloadSession {
    data class Item(val videoId: String, val song: Song, val progress: DownloadProgress)

    data class State(val items: List<Item> = emptyList()) {
        val waiting: Int get() = items.count { !it.progress.settled }
        val finished: Int get() = items.count { it.progress is DownloadProgress.Done }
        val failed: Int get() = items.count { it.progress is DownloadProgress.Failed }
    }

    val state: StateFlow<State> by lazy {
        Downloads.requestsFlow().map { requests ->
            State(
                requests.filter { it.state != DownloadQueueState.CANCELLED }.map { r ->
                    val progress = when (r.state) {
                        DownloadQueueState.QUEUED, DownloadQueueState.PAUSED -> DownloadProgress.Queued
                        DownloadQueueState.RUNNING -> DownloadProgress.Running(r.fraction())
                        DownloadQueueState.COMPLETED -> DownloadProgress.Done
                        DownloadQueueState.FAILED -> DownloadProgress.Failed(r.lastError ?: "Download failed")
                        DownloadQueueState.CANCELLED -> DownloadProgress.Failed("Cancelled")
                    }
                    Item(r.song.id, r.song.toSong(), progress)
                },
            )
        }.stateIn(Downloads.scope, SharingStarted.Eagerly, State())
    }
}

/**
 * Downloads as the Cover Glow screens see them, carried out by Metrolist's
 * [SongDownloadManager] and read from Metrolist's database. Which albums and
 * playlists were downloaded as a whole is Sonder's own record, since Metrolist
 * tracks songs (and auto-synced playlists) rather than collections.
 */
object Downloads {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val json = Json { ignoreUnknownKeys = true }
    private val collectionsSerializer = ListSerializer(SavedCollection.serializer())

    private val manager: SongDownloadManager? get() = KoinPlatform.getKoinOrNull()?.getOrNull()
    private val database: MusicDatabase? get() = KoinPlatform.getKoinOrNull()?.getOrNull()

    internal fun requestsFlow() = manager?.requests ?: flowOf(emptyList())

    /** Downloaded songs by video id. The value is a location string kept for the old size readout. */
    val saved: StateFlow<Map<String, String>> by lazy {
        (database?.dao()?.downloadedSongsByCreateDateAsc() ?: emptyFlow())
            .map { list -> list.associate { it.song.id to "" } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    }

    /** Songs queued or downloading right now. */
    val active: StateFlow<Map<String, DownloadState>> by lazy {
        requestsFlow().map { requests ->
            requests.mapNotNull { r ->
                when (r.state) {
                    DownloadQueueState.QUEUED, DownloadQueueState.PAUSED -> r.song.id to DownloadState.Queued
                    DownloadQueueState.RUNNING -> r.song.id to DownloadState.Running(r.fraction())
                    else -> null
                }
            }.toMap()
        }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    }

    private val _collections = MutableStateFlow<Map<String, SavedCollection>>(emptyMap())
    val collections: StateFlow<Map<String, SavedCollection>> = _collections.asStateFlow()
    private var collectionsFile: java.io.File? = null

    fun init(context: Context) {
        if (collectionsFile != null) return
        val file = java.io.File(context.filesDir, "sonder_download_collections.json")
        collectionsFile = file
        _collections.value = runCatching { json.decodeFromString(collectionsSerializer, file.readText()) }
            .getOrDefault(emptyList()).associateBy { it.id }
    }

    private fun writeCollections(map: Map<String, SavedCollection>) {
        _collections.value = map
        collectionsFile?.let { f -> runCatching { f.writeText(json.encodeToString(collectionsSerializer, map.values.toList())) } }
    }

    fun recordCollection(target: DownloadTarget, songs: List<Song>) {
        val entry = SavedCollection(target.id, target.title, target.subtitle, target.thumbnailUrl, target.playlist, songs.map { it.videoId })
        writeCollections(_collections.value + (target.id to entry))
    }

    suspend fun getDownloadedSongs(context: Context): List<Song> = withContext(Dispatchers.IO) {
        database?.dao()?.downloadedSongsByCreateDateAsc()?.first().orEmpty().map { it.toSongItem().toSong() }.reversed()
    }

    suspend fun deleteCollection(context: Context, id: String): Boolean {
        val entry = _collections.value[id] ?: return false
        val m = manager ?: return false
        val songs = withContext(Dispatchers.IO) { database?.dao()?.downloadedSongsByCreateDateAsc()?.first().orEmpty() }
            .filter { it.song.id in entry.videoIds }
        songs.forEach { m.removeDownload(it.toSongItem()) }
        writeCollections(_collections.value - id)
        return true
    }

    suspend fun deleteAll(context: Context): Int {
        val count = saved.value.size
        val ok = manager?.clearDownloads() == true
        if (ok) writeCollections(emptyMap())
        return if (ok) count else 0
    }

    fun cancel(videoId: String) {
        val m = manager ?: return
        val request = m.requests.value.firstOrNull { it.song.id == videoId } ?: return
        m.cancel(request.song)
    }
}

private fun com.metrolist.android.playback.DownloadRequest.fraction(): Float {
    val total = totalBytes ?: return 0f
    return if (total > 0) (downloadedBytes.toFloat() / total).coerceIn(0f, 1f) else 0f
}

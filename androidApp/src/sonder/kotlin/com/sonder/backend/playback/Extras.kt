package com.sonder.backend.playback

import com.metrolist.android.playback.PlayerConnection
import com.sonder.backend.model.LikeStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.mp.KoinPlatform

private val extrasScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private val connection: PlayerConnection? get() = KoinPlatform.getKoinOrNull()?.getOrNull()

/** The sleep timer sheet's view of Metrolist's sleep timer. */
object SleepTimer {
    val PRESETS = listOf(5, 10, 15, 30, 45, 60)

    private val state by lazy {
        (connection?.sleepTimerState ?: flowOf(null)).stateIn(extrasScope, SharingStarted.Eagerly, null)
    }

    /** Wall-clock end of the timer, or null when off or set to the end of the song. */
    val deadline: StateFlow<Long?> by lazy {
        state.map { s -> s?.takeIf { it.isActive && !it.stopAfterCurrentSong }?.remainingMs?.let { System.currentTimeMillis() + it } }
            .stateIn(extrasScope, SharingStarted.Eagerly, null)
    }

    val minutes: StateFlow<Int?> by lazy {
        state.map { s -> s?.takeIf { it.isActive }?.totalDurationMs?.let { (it / 60_000L).toInt() } }
            .stateIn(extrasScope, SharingStarted.Eagerly, null)
    }

    val afterTrack: StateFlow<Boolean> by lazy {
        state.map { it?.isActive == true && it.stopAfterCurrentSong }.stateIn(extrasScope, SharingStarted.Eagerly, false)
    }

    fun remainingMs(): Long? = connection?.sleepTimerState?.value?.takeIf { it.isActive }?.remainingMs

    fun start(minutes: Int) {
        connection?.startSleepTimer(minutes * 60_000L, fadeOut = true)
    }

    fun startAfterTrack() {
        connection?.stopAfterCurrentSong(fadeOut = true)
    }

    fun cancel() {
        connection?.cancelSleepTimer()
    }
}

/** What's playing, as the song details sheet lists it. */
object NerdStats {
    data class Stats(
        val mimeType: String?,
        val bitrateKbps: Int?,
        val sampleRateHz: Int?,
        val bitDepth: Int? = null,
        val client: String? = null,
    )

    val current: StateFlow<Stats?> by lazy {
        (connection?.currentPlaybackResource ?: flowOf(null))
            .map { r -> r?.let { Stats(it.mimeType, it.bitrate?.div(1000), it.sampleRate, client = it.clientName) } }
            .stateIn(extrasScope, SharingStarted.Eagerly, null)
    }

    fun codecLabel(mime: String?): String? = when {
        mime == null -> null
        mime.contains("opus", true) || mime.contains("webm", true) -> "Opus"
        mime.contains("mp4", true) || mime.contains("aac", true) -> "AAC"
        mime.contains("flac", true) -> "FLAC"
        mime.contains("mpeg", true) -> "MP3"
        else -> mime.substringAfter('/').uppercase()
    }
}

/** Loudness normalisation applied to what's playing, from YouTube's loudness figure. */
object AudioOutputStatus {
    data class Status(val loudnessGainDb: Double?)

    val current: StateFlow<Status> by lazy {
        (connection?.currentPlaybackResource ?: flowOf(null))
            .map { r -> Status(r?.loudnessDb?.let { -it }) }
            .stateIn(extrasScope, SharingStarted.Eagerly, Status(null))
    }
}

/**
 * Whether disliking [targetVideoId] should skip past it: only when it is the
 * track playing now and it wasn't already disliked.
 */
fun shouldSkipAfterDislike(previousStatus: LikeStatus?, targetVideoId: String, currentVideoId: String?): Boolean =
    previousStatus != LikeStatus.DISLIKE && targetVideoId == currentVideoId

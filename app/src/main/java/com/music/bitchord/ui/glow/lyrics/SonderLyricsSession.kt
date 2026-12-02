/*
 * The playing song's lyrics, found the way Metrolist finds them (see SonderLyricsRepository) and
 * held as Metrolist's own model, which its lyrics view, menu and dialogs read directly.
 */
package com.music.bitchord.ui.glow.lyrics

import android.content.Context
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import com.metrolist.shared.model.MlxDocument
import com.metrolist.shared.repository.LyricsProviderSearch
import com.metrolist.shared.repository.SonderLyricsRepository
import com.metrolist.shared.repository.USER_LYRICS_PROVIDER
import com.metrolist.shared.settings.Settings
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SonderLyricsState(
    val videoId: String? = null,
    /** The lyrics as the source sent them (LRC, rich-sync LRC, TTML or MLX). */
    val raw: String? = null,
    /** Which source, as Metrolist names it ("LrcLib", "BetterLyrics", "User"…). */
    val provider: String? = null,
    val entries: List<LyricsEntry> = emptyList(),
    val document: MlxDocument? = null,
    val isLoading: Boolean = false,
    /** The lookup has finished (with or without lyrics). */
    val checked: Boolean = false,
    /** The lyrics are the listener's own edit. */
    val edited: Boolean = false,
    val queryTitle: String? = null,
    val queryArtist: String? = null,
    /** This song's own timing nudge, in ms (Metrolist's per-song offset). */
    val timingOffsetMs: Int = 0,
    val providerSearch: LyricsProviderSearch? = null,
    /** The song's writers: the lyrics document's own, else YouTube Music's credits. */
    val songwriters: List<String> = emptyList(),
    /** Lines being translated right now, for the view's shimmer. */
    val translationProgress: com.metrolist.shared.model.LyricsTranslationProgress = com.metrolist.shared.model.LyricsTranslationProgress(),
    /** "AI translation for this track" in the lyrics menu (Metrolist's manual translation). */
    val manualAiTranslation: Boolean = false,
)

class SonderLyricsSession(
    private val context: Context,
    private val scope: CoroutineScope,
    private val isOnline: () -> Boolean,
) {
    private val _state = MutableStateFlow(SonderLyricsState())

    /** Translation failures, each to be shown once (Metrolist's snackbar). */
    val translationFailures = kotlinx.coroutines.flow.MutableSharedFlow<com.metrolist.shared.api.lyrics.LyricsTranslationFailure>(extraBufferCapacity = 4)

    /** The lines as parsed, before translation and romanization are added to them. */
    private var parsedEntries: List<LyricsEntry> = emptyList()
    private var enrichJob: Job? = null
    val state: StateFlow<SonderLyricsState> = _state.asStateFlow()

    private data class Request(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val album: String?,
        val localUri: String?,
        val isVideo: Boolean,
    )

    private var request: Request? = null
    private var job: Job? = null
    private var loadedFor: List<Any?>? = null
    private val offsets by lazy { context.getSharedPreferences("metrolist_lyrics_offsets", Context.MODE_PRIVATE) }

    /** Called as the playing track changes; a no-op when its lyrics are already loaded. */
    fun load(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        localUri: String?,
        fresh: Boolean,
        isVideo: Boolean,
    ) {
        val key = listOf(
            videoId,
            Settings.shared.lyricsProviderOrder,
            Settings.shared.lyricsEnabledProviders,
            Settings.shared.lyricsYoutubeCaptionsEnabled,
            Settings.shared.preferWordSyncedLyrics,
        )
        if (!fresh && loadedFor == key) return
        // The duration lands a beat after the track; a database match needs it.
        if (localUri == null && durationMs <= 0L) return
        loadedFor = key
        val r = Request(videoId, title, artist, durationMs, album, localUri, isVideo)
        request = r
        job?.cancel()
        _state.value.providerSearch?.cancel()
        enrichJob?.cancel()
        parsedEntries = emptyList()
        val query = com.music.bitchord.data.LyricsQuery.of(title, artist, isVideo)
        _state.value = SonderLyricsState(
            videoId = videoId,
            isLoading = true,
            queryTitle = query.title,
            queryArtist = query.artist,
            timingOffsetMs = offsets.getInt(videoId, 0),
        )
        job = scope.launch {
            // The listener's own edit beats every source.
            val edit = withContext(Dispatchers.IO) { com.music.bitchord.data.UserLyrics.getText(context, videoId) }
            if (edit != null) {
                show(r, edit, USER_LYRICS_PROVIDER, edited = true, done = true)
                return@launch
            }
            // A downloaded file carries the lyrics found when it was saved: shown at once, and the
            // only lyrics there are offline. Online they stand in until a source answers.
            val embedded = r.localUri?.let { com.music.bitchord.data.lyrics.EmbeddedLyrics.rawFor(context, it) }
            if (embedded != null) show(r, embedded, LOCAL_FILE, done = !isOnline())
            if (embedded != null && !isOnline()) return@launch
            val found = runCatching {
                SonderLyricsRepository.getLyrics(
                    videoId = videoId,
                    title = query.title,
                    artist = query.artist,
                    duration = r.durationMs.takeIf { it > 0 },
                    album = album,
                    skipCache = fresh,
                    isVideoContext = isVideo,
                    isOnline = isOnline,
                ) { better -> if (request == r) show(r, better.lyrics, better.provider, done = false) }
            }.getOrNull()
            if (request != r) return@launch
            launch {
                val writers = SonderLyricsRepository.getSongwriters(videoId, isOnline)
                if (request == r && writers.isNotEmpty()) _state.update { if (it.songwriters.isEmpty()) it.copy(songwriters = writers) else it }
            }
            when {
                found != null -> show(r, found.lyrics, found.provider, edited = found.isUserSelected && found.provider == USER_LYRICS_PROVIDER, done = true)
                embedded != null -> show(r, embedded, LOCAL_FILE, done = true)
                else -> _state.update { it.copy(raw = null, provider = null, entries = emptyList(), document = null, isLoading = false, checked = true) }
            }
        }
    }

    private fun show(r: Request, raw: String, provider: String, edited: Boolean = false, done: Boolean) {
        if (request != r) return
        val document = LyricsUtils.parseMlxDocument(raw)
        val entries = document?.lines ?: LyricsUtils.parseLyrics(raw)
        parsedEntries = entries
        _state.update {
            it.copy(
                raw = raw,
                provider = provider,
                entries = entries,
                document = document,
                songwriters = document?.song?.songwriters?.takeIf { it.isNotEmpty() } ?: it.songwriters,
                edited = edited,
                isLoading = !done,
                checked = done || entries.isNotEmpty(),
            )
        }
        if (done) enrich()
    }

    /**
     * Metrolist's enrichment: translation (when "Show translations" or this song's AI translation
     * is on) and romanization, added to the lines already showing. Run again when those
     * settings change.
     */
    fun enrich() {
        val r = request ?: return
        val entries = parsedEntries
        enrichJob?.cancel()
        if (entries.isEmpty()) return
        val manual = _state.value.manualAiTranslation
        enrichJob = scope.launch {
            try {
                val enriched = enrichment.enrichLyricsEntries(
                    r.videoId,
                    entries,
                    forceAiTranslation = manual,
                    onTranslationProgress = { progress ->
                        if (request == r) _state.update { it.copy(translationProgress = progress) }
                    },
                    onTranslationFailure = { failure ->
                        if (request == r) {
                            _state.update { it.copy(manualAiTranslation = false, translationProgress = com.metrolist.shared.model.LyricsTranslationProgress()) }
                            translationFailures.tryEmit(failure)
                        }
                    },
                )
                if (request == r && parsedEntries === entries) _state.update { it.copy(entries = enriched) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Sonder", "lyrics enrichment failed", e)
            } finally {
                if (request == r) _state.update { it.copy(translationProgress = com.metrolist.shared.model.LyricsTranslationProgress()) }
            }
        }
    }

    /** The lyrics menu's "AI translation for this track". */
    fun setManualAiTranslation(enabled: Boolean) {
        _state.update { it.copy(manualAiTranslation = enabled) }
        enrich()
    }

    fun refetch(title: String? = null, artist: String? = null) {
        val r = request ?: return
        val retitled = r.copy(title = title ?: r.title, artist = artist ?: r.artist)
        load(retitled.videoId, retitled.title, retitled.artist, retitled.durationMs, retitled.album, retitled.localUri, fresh = true, isVideo = retitled.isVideo && title == null)
    }

    /** Starts "Choose lyrics": every source asked with [title] and [artist], each answer shown as it lands. */
    fun loadProviders(title: String?, artist: String?) {
        val r = request ?: return
        _state.value.providerSearch?.cancel()
        val t = title ?: _state.value.queryTitle ?: r.title
        val a = artist ?: _state.value.queryArtist ?: r.artist
        val search = LyricsProviderSearch(scope, Settings.shared.lyricsProviderOrder) { provider ->
            if (provider == LyricsProvider.LYPRIO && !SonderLyricsRepository.lyprioAvailable) {
                emptyList()
            } else {
                SonderLyricsRepository.getProviderResultsFlow(r.videoId, t, a, r.durationMs.takeIf { it > 0 }, r.album, provider).toList()
            }
        }
        _state.update { it.copy(providerSearch = search) }
    }

    /** Uses a result picked in "Choose lyrics" and keeps it for this song. */
    fun select(result: LyricsProviderResult) {
        val r = request ?: return
        job?.cancel()
        scope.launch(Dispatchers.IO) { SonderLyricsRepository.selectProviderResult(r.videoId, result) }
        show(r, result.lyrics, result.providerName, done = true)
    }

    fun setTimingOffset(ms: Int) {
        val id = request?.videoId ?: return
        offsets.edit().apply { if (ms == 0) remove(id) else putInt(id, ms) }.apply()
        _state.update { it.copy(timingOffsetMs = ms) }
    }

    /** Metrolist's editor saved (or reverted) this song's lyrics: show what is stored now. */
    fun editorChanged() {
        val r = request ?: return
        scope.launch {
            val text = withContext(Dispatchers.IO) { com.music.bitchord.data.UserLyrics.getText(context, r.videoId) }
            if (text != null) {
                job?.cancel()
                show(r, text, USER_LYRICS_PROVIDER, edited = true, done = true)
            } else {
                refetch()
            }
        }
    }

    fun removeEdit() {
        val r = request ?: return
        com.music.bitchord.data.UserLyrics.remove(context, r.videoId)
        refetch()
    }

    companion object {
        private val enrichment by lazy {
            val http = SonderLyricsRepository.http
            val catalog = com.metrolist.shared.api.lyrics.AiModelCatalog(http)
            com.metrolist.shared.repository.SonderLyricsEnrichment(
                com.metrolist.shared.api.lyrics.LyricsTranslationClient(http, catalog),
                catalog,
            )
        }

        /** The lyrics written into a downloaded song's own file. */
        const val LOCAL_FILE = "Local"
    }
}

/**
 * Metrolist's lines as Sonder's older model, for the parts that still read it: translation,
 * the share card and the lyrics editor.
 */
fun List<LyricsEntry>.toLyricLines(): List<LyricLine> {
    val out = mutableListOf<LyricLine>()
    for (e in this) {
        val words = e.words.orEmpty().filter { !it.isLineTimed }.map {
            LyricWord((it.startTime * 1000).toLong(), (it.endTime * 1000).toLong(), it.text)
        }
        val line = LyricLine(timeMs = e.time, text = e.text, words = words)
        if (e.isBackground && out.isNotEmpty() && out.last().background == null) {
            out[out.lastIndex] = out.last().copy(background = line)
        } else if (!e.isBackground) {
            out += line
        }
    }
    return out
}

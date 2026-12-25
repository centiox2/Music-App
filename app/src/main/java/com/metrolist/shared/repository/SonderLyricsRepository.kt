/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Metrolist's LyricsRepository.getLyrics and getProviderResultsFlow, ported to Sonder: the same
 * order (Lyprio and its lrc.red / LrcLib fallbacks first, then the listener's order, YouTube
 * captions and YouTube Music last), the same "is this answer better" rules, the same 10 s per
 * source, and a week-long "nothing found" so a song without lyrics isn't asked about on every
 * play. Metrolist keeps all of it in its database; Sonder keeps one small file per song.
 */
package com.metrolist.shared.repository

import android.content.Context
import com.metrolist.shared.api.lyrics.LyprioLyricsProvider
import com.metrolist.shared.api.lyrics.LyricsClient
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.api.lyrics.lyricsTimingKind
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import com.metrolist.shared.model.LyricsTimingKind
import com.metrolist.shared.model.MlxSong
import com.metrolist.shared.model.lyricsProviderLabel
import com.metrolist.shared.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import com.metrolist.shared.model.LyricsWithProvider as LyricsWithProviderModel

object SonderLyricsRepository {
    const val PROVIDER_TIMEOUT_MS = 10_000L
    private const val PROVIDER_RESULTS_CONCURRENCY = 12
    private const val NEGATIVE_CACHE_TTL_MS = 7 * 24 * 60 * 60_000L
    private const val MAX_FILES = 3_000
    private const val NOT_FOUND = "LYRICS_NOT_FOUND"

    private lateinit var appContext: Context
    internal val context: Context get() = appContext
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    internal val http: HttpClient get() = httpClient

    private val httpClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            expectSuccess = false
            engine { preconfigured = com.music.bitchord.data.Http.transportClient }
        }
    }

    private val lyprio: LyprioLyricsProvider? by lazy {
        LyprioLyricsProvider.createOrNull(
            httpClient,
            com.metrolist.shared.BuildConfig.LYPRIO_BASE_URL,
            com.metrolist.shared.BuildConfig.LYPRIO_HMAC_KEY,
        )
    }

    /** Metrolist's YouTube lyrics and captions, on the app's own InnerTubeX client. */
    val youtubeLyricsApi by lazy {
        com.metrolist.shared.youtube.lyrics.InnerTubeLyricsApi(com.music.bitchord.data.innertube.InnerTubeXResolver.lyricsInnerTube)
    }

    val client: LyricsClient by lazy { LyricsClient(httpClient, youtubeLyricsApi, lyprio) }

    /** Whether this build can ask Lyprio (it needs an address and key at build time). */
    val lyprioAvailable: Boolean get() = lyprio != null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    // ---- The saved copy ----

    @Serializable
    private data class Entity(
        val lyrics: String = "",
        val provider: String = NOT_FOUND,
        val isUserSelected: Boolean = false,
        val missLookupKey: String? = null,
        val missExpiresAt: Long? = null,
        val savedAt: Long = 0L,
    )

    private fun dir(): File = File(appContext.filesDir, "metrolist_lyrics").apply { mkdirs() }

    private fun file(videoId: String) = File(dir(), videoId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    private fun read(videoId: String): Entity? =
        runCatching { file(videoId).takeIf { it.exists() }?.readText()?.let { json.decodeFromString(Entity.serializer(), it) } }
            .getOrNull()
            ?.also { file(videoId).setLastModified(System.currentTimeMillis()) }

    private fun write(videoId: String, entity: Entity) {
        runCatching {
            file(videoId).writeText(json.encodeToString(Entity.serializer(), entity.copy(savedAt = System.currentTimeMillis())))
            val files = dir().listFiles().orEmpty()
            if (files.size > MAX_FILES) files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
        }
    }

    fun clearSaved(): Int {
        val files = dir().listFiles().orEmpty()
        files.forEach { it.delete() }
        return files.size
    }

    fun savedSizeBytes(): Long = dir().listFiles()?.sumOf { it.length() } ?: 0L

    /**
     * The saved copy, as Metrolist's `cachedLyricsResult` takes it: only from a source still in
     * the order (a source switched off since isn't reused), unless it was picked by hand.
     */
    private fun cachedResult(entity: Entity?, providers: List<LyricsProvider>): LyricsWithProviderModel? =
        entity?.takeIf {
            it.provider != NOT_FOUND && it.lyrics.isNotBlank() &&
                (it.isUserSelected || isLocalLyricsProvider(it.provider) || providerPriority(it.provider, providers) != Int.MAX_VALUE) &&
                (isLocalLyricsProvider(it.provider) || usableProviderLyrics(LyricsUtils.parseLyrics(it.lyrics)))
        }?.let { LyricsWithProviderModel(it.lyrics, it.provider, isUserSelected = it.isUserSelected) }

    private val songwriters = object : LinkedHashMap<String, List<String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 100
    }

    /** The song's writers, from YouTube Music's credits page (Metrolist's `getSongwriters`). */
    suspend fun getSongwriters(videoId: String, isOnline: () -> Boolean = { true }): List<String> {
        synchronized(songwriters) { songwriters[videoId] }?.let { return it }
        if (!isOnline()) return emptyList()
        return try {
            val found = withContext(Dispatchers.IO) {
                com.metrolist.shared.api.lyrics.YouTubeLyricsProvider.extractSongwriters(youtubeLyricsApi.browse("MPTC$videoId"))
            }
            synchronized(songwriters) { songwriters[videoId] = found }
            found
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ---- Lookups ----

    fun configuredProviders(): List<LyricsProvider> =
        LyricsProvider.preferredProvidersForFetch(
            LyricsProvider.parseUserOrderFromStoredCsv(Settings.shared.lyricsProviderOrder),
            LyricsProvider.parseEnabledFromStoredCsv(Settings.shared.lyricsEnabledProviders),
            Settings.shared.lyricsYoutubeCaptionsEnabled,
        )

    @Serializable
    private data class LookupKey(
        val videoId: String,
        val title: String,
        val artist: String,
        val duration: Long?,
        val album: String?,
        val providers: List<LyricsProvider>,
        val isVideoContext: Boolean,
        val preferWordSynced: Boolean,
    )

    private fun lookupKey(
        videoId: String,
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        preferred: List<LyricsProvider>,
        isVideoContext: Boolean,
    ): LookupKey {
        val providers =
            (preferred + if (isVideoContext) listOf(LyricsProvider.SIMPMUSIC) else emptyList())
                .filter { it != LyricsProvider.AUTO }
                .distinct()
                // Metrolist puts Lyprio, then its lrc.red and LrcLib fallbacks, ahead of the
                // listener's order. That only applies when Lyprio can be asked: without its key
                // the fallbacks went first anyway and overrode the order the listener set.
                .let { if (lyprioAvailable) LyricsProvider.automaticFetchOrder(it) else it.filter { p -> p != LyricsProvider.LYPRIO } }
        return LookupKey(videoId, title, artist, duration, album, providers, isVideoContext, Settings.shared.preferWordSyncedLyrics)
    }

    private fun providerPriority(provider: String, providers: List<LyricsProvider>): Int =
        providers.indexOf(
            if (provider == "YouTube Subtitle") LyricsProvider.YOUTUBESUBTITLE
            else LyricsProvider.parseTokenFromSettings(provider.substringBefore('/')),
        ).takeIf { it >= 0 } ?: Int.MAX_VALUE

    /**
     * The lyrics for a song, as Metrolist finds them. [onLyricsAvailable] is told about each
     * better answer as it arrives, so the player shows the first lyrics found while a source
     * further up the order (or one with word timing) is still being asked.
     */
    suspend fun getLyrics(
        videoId: String,
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        skipCache: Boolean = false,
        isVideoContext: Boolean = false,
        isOnline: () -> Boolean = { true },
        settleBeforeNetworkMs: Long = 0L,
        onLyricsAvailable: suspend (LyricsWithProviderModel) -> Unit = {},
    ): LyricsWithProviderModel? = withContext(Dispatchers.IO) {
        val preferWordSynced = Settings.shared.preferWordSyncedLyrics
        val preferredTiming = if (preferWordSynced) LyricsTimingKind.WORD_SYNCED else LyricsTimingKind.LINE_SYNCED
        val key = lookupKey(videoId, title, artist, duration, album, configuredProviders(), isVideoContext)
        val providers = key.providers
        val keyText = json.encodeToString(key)
        val cached = read(videoId)
        val now = System.currentTimeMillis()
        if (!skipCache && cached?.provider == NOT_FOUND && cached.missLookupKey == keyText &&
            (cached.missExpiresAt ?: 0L) > now
        ) {
            return@withContext null
        }
        val cachedResult = cachedResult(cached, providers)
        if (!skipCache && cachedResult != null &&
            (
                cachedResult.isUserSelected ||
                    (
                        providerPriority(cachedResult.provider, providers) == 0 &&
                            lyricsTimingKind(LyricsUtils.parseLyrics(cachedResult.lyrics)) >= preferredTiming
                    )
            )
        ) {
            return@withContext cachedResult
        }

        var finalResult = cachedResult.takeUnless { skipCache }
        var bestTiming = finalResult?.let { lyricsTimingKind(LyricsUtils.parseLyrics(it.lyrics)) } ?: LyricsTimingKind.UNSYNCED
        var bestIndex = finalResult?.let { providerPriority(it.provider, providers) } ?: Int.MAX_VALUE
        var hadFailure = false
        finalResult?.let { onLyricsAvailable(it) }

        // Offline, provider requests only time out; keep what is saved and cache no miss.
        if (!isOnline()) return@withContext finalResult
        // Cancelled here by a skip, the providers are never asked at all.
        if (settleBeforeNetworkMs > 0) delay(settleBeforeNetworkMs)

        for ((index, provider) in providers.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (bestTiming >= preferredTiming && index >= bestIndex) continue
            val fetch = fetchProvider(videoId, title, artist, duration, album, provider, allSources = false, isVideoContext = isVideoContext)
            hadFailure = hadFailure || fetch.failed
            for (candidate in fetch.lyrics) {
                val parsed = LyricsUtils.parseLyrics(candidate.lyrics)
                if (!usableProviderLyrics(parsed)) {
                    hadFailure = true
                    continue
                }
                val timing = lyricsTimingKind(parsed)
                val synced = timing != LyricsTimingKind.UNSYNCED
                val bestSynced = bestTiming != LyricsTimingKind.UNSYNCED
                val better =
                    if (preferWordSynced && timing != bestTiming) {
                        timing > bestTiming
                    } else {
                        (synced && !bestSynced) ||
                            (synced == bestSynced && (index < bestIndex || (index == bestIndex && timing > bestTiming)))
                    }
                if (finalResult == null || better) {
                    finalResult = candidate
                    bestTiming = timing
                    bestIndex = index
                    currentCoroutineContext().ensureActive()
                    onLyricsAvailable(candidate)
                }
            }
            if (bestTiming >= preferredTiming && index >= bestIndex) break
        }

        val selected = finalResult
        android.util.Log.i(
            "Sonder",
            "lyrics for $videoId: ${selected?.provider ?: "none"}; order ${providers.joinToString { it.name }}",
        )
        if (skipCache && selected == null && cachedResult != null) return@withContext null
        if (selected?.isComplete != false && (selected != null || !hadFailure)) {
            if (cached?.isUserSelected != true || selected != null) {
                write(
                    videoId,
                    Entity(
                        lyrics = selected?.lyrics.orEmpty(),
                        provider = selected?.provider ?: NOT_FOUND,
                        missLookupKey = if (selected == null) keyText else null,
                        missExpiresAt = if (selected == null) now + NEGATIVE_CACHE_TTL_MS else null,
                    ),
                )
            }
        }
        selected
    }

    /** Every source's answers for the lyrics menu's "Choose lyrics", each as soon as it lands. */
    fun getProviderResultsFlow(
        videoId: String?,
        title: String,
        artist: String,
        duration: Long?,
        album: String? = null,
        provider: LyricsProvider,
    ): Flow<LyricsProviderResult> =
        channelFlow {
            val results =
                if (provider == LyricsProvider.USER) {
                    listOfNotNull(
                        videoId?.let { com.music.bitchord.data.UserLyrics.getText(appContext, it) }
                            ?.let { LyricsWithProviderModel(it, USER_LYRICS_PROVIDER, isUserSelected = true) },
                    )
                } else {
                    resultsSemaphore.withPermit {
                        fetchProvider(videoId, title, artist, duration, album, provider, allSources = true).lyrics
                    }
                }
            for (result in results) {
                val document = LyricsUtils.parseMlxDocument(result.lyrics)
                val parsed = document?.lines ?: LyricsUtils.parseLyrics(result.lyrics)
                if (provider != LyricsProvider.USER && !usableProviderLyrics(parsed)) continue
                send(
                    LyricsProviderResult(
                        provider = provider,
                        providerName = lyricsProviderLabel(result.provider, document) ?: result.provider,
                        lyrics = result.lyrics,
                        timingKind = lyricsTimingKind(parsed),
                        song =
                            MlxSong(
                                title = document?.song?.title?.takeIf(String::isNotBlank) ?: title,
                                artist = document?.song?.artist?.takeIf(String::isNotBlank) ?: artist,
                                album = document?.song?.album?.takeIf(String::isNotBlank) ?: album,
                                durationMs = document?.song?.durationMs?.takeIf { it > 0 } ?: duration,
                            ),
                        preview = lyricsResultPreview(parsed),
                    ),
                )
            }
        }.flowOn(Dispatchers.IO)

    private val resultsSemaphore = Semaphore(PROVIDER_RESULTS_CONCURRENCY)

    /** Keeps a hand-picked result for the song, ahead of every source from now on. */
    fun selectProviderResult(videoId: String, result: LyricsProviderResult) {
        write(videoId, Entity(lyrics = result.lyrics, provider = result.providerName, isUserSelected = true))
    }

    private data class ProviderFetch(
        val lyrics: List<LyricsWithProviderModel> = emptyList(),
        val failed: Boolean = false,
    )

    private suspend fun fetchProvider(
        videoId: String?,
        title: String,
        artist: String,
        duration: Long?,
        album: String?,
        provider: LyricsProvider,
        allSources: Boolean,
        isVideoContext: Boolean = false,
    ): ProviderFetch {
        val id = videoId?.takeIf { it.isNotBlank() }
        return try {
            withTimeoutOrNull(
                (if (provider == LyricsProvider.LYPRIO) LyprioLyricsProvider.SEARCH_TIMEOUT_MS else PROVIDER_TIMEOUT_MS).milliseconds,
            ) {
                ProviderFetch(
                    lyrics =
                        if (allSources) {
                            client.getLyricsResults(title, artist, duration, album, id, provider, isVideoContext)
                        } else {
                            listOfNotNull(
                                client.getLyrics(
                                    title, artist, duration, album, id, provider, isVideoContext,
                                    singleAttempt = lyprioAvailable && provider in LyricsProvider.lyprioFallbacks,
                                ),
                            )
                        },
                )
            } ?: ProviderFetch(failed = true)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            ProviderFetch(failed = true)
        }
    }

    /**
     * A track's lyrics for the parts of the app outside the player (the lock-screen line,
     * Automix's vocal mask, download tagging): the file's own when it has timed ones, else
     * Metrolist's lookup, sharing the player's saved copies.
     */
    suspend fun linesFor(
        context: Context,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        localUri: String?,
    ): List<com.metrolist.shared.model.LyricsEntry>? {
        localUri?.let { com.music.bitchord.data.lyrics.EmbeddedLyrics.rawFor(context, it) }
            ?.let(::entriesOf)
            ?.takeIf { lines -> lines.any { it.time > 0L } }
            ?.let { return it }
        val query = com.music.bitchord.data.LyricsQuery.of(title, artist, false)
        val found = runCatching {
            getLyrics(videoId, query.title, query.artist, durationMs.takeIf { it > 0 }, album)
        }.getOrNull() ?: return null
        return entriesOf(found.lyrics)
    }

    fun entriesOf(raw: String): List<com.metrolist.shared.model.LyricsEntry>? =
        (LyricsUtils.parseMlxDocument(raw)?.lines ?: LyricsUtils.parseLyrics(raw)).takeIf { lines -> lines.any { it.text.isNotBlank() } }

    /** Line-timed LRC (`[mm:ss.xx]text`), the form every player reads from a file's lyrics field. */
    fun plainLrc(entries: List<com.metrolist.shared.model.LyricsEntry>): String =
        entries.filter { !it.isBackground }.joinToString("\n") { e ->
            if (e.time <= 0L && entries.none { it.time > 0L }) {
                e.text
            } else {
                val t = e.time.coerceAtLeast(0L)
                "[%02d:%02d.%02d]%s".format(java.util.Locale.ROOT, t / 60_000, (t / 1000) % 60, (t % 1000) / 10, e.text)
            }
        }

    // ---- The listener's own lyrics (Metrolist's editor saves here) ----

    private fun draftFile(videoId: String) =
        File(File(appContext.filesDir, "lyrics_drafts").apply { mkdirs() }, videoId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".txt")

    /** The editor's unfinished text, kept while it doesn't parse yet. */
    suspend fun getUserLyricsDraft(videoId: String): String? = withContext(Dispatchers.IO) {
        draftFile(videoId).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    }

    /** Saves the listener's lyrics for a song (and the editor's draft, when it has one). */
    suspend fun saveCustomLyrics(videoId: String, lyricsText: String, draft: String? = null) = withContext(Dispatchers.IO) {
        com.music.bitchord.data.UserLyrics.save(appContext, videoId, lyricsText)
        if (draft.isNullOrBlank()) draftFile(videoId).delete() else draftFile(videoId).writeText(draft)
    }

    /** Back to the sources' lyrics for the song. */
    suspend fun revertUserLyrics(videoId: String) = withContext(Dispatchers.IO) {
        com.music.bitchord.data.UserLyrics.remove(appContext, videoId)
        draftFile(videoId).delete()
    }
}

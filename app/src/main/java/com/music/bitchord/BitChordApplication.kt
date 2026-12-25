@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.music.bitchord

import android.app.Application
import androidx.annotation.OptIn
import androidx.compose.ui.ComposeUiFlags
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.bitmapFactoryMaxParallelism
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.OkHttpClient
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.data.DebugLog
import com.music.bitchord.data.Http
import com.music.bitchord.data.YouTubeThumbnailFallback
import androidx.appcompat.app.AppCompatDelegate
import com.music.bitchord.data.canvas.CanvasCache
import com.music.bitchord.data.smb.SmbCoverFetcher
import com.music.bitchord.data.webdav.WebDavCoilAuth
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.spotify.SpotifyLibrary
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.LastPlayed
import com.music.bitchord.playback.BoundedContextPersistence
import com.music.bitchord.playback.OriginalVersion
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.AndroidStreamHooks
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.scrobbling.ScrobbleRetry
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SearchHistory
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.PlaylistSync
import androidx.work.Configuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.concurrent.thread

class BitChordApplication : Application(), SingletonImageLoader.Factory, Configuration.Provider {

    init {
        // SLF4J (through Ktor) has no provider here and says so on System.err, which
        // R8's Log stripping cannot reach. Only errors from its own setup in a release
        // build. In the constructor, ahead of the content providers that can reach it first.
        if (!BuildConfig.DEBUG) System.setProperty("slf4j.internal.verbosity", "ERROR")
    }

    /** Asked for on first use rather than at launch; see [PlaylistSync.init]. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    @OptIn(UnstableApi::class)
    /**
     * Android asking for memory back. Pictures are the bulk of what the app holds and are cheap to
     * fetch again from disk, so the in-memory ones go first: all of them when the app is in the
     * background or memory is critical, half when it's merely running low. On a 1 GB TV this is
     * what keeps the music playing instead of the process being killed.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val cache = runCatching { SingletonImageLoader.get(this).memoryCache }.getOrNull() ?: return
        @Suppress("DEPRECATION")
        when {
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> cache.clear()
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(cache.size / 2)
        }
    }

    @kotlin.OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate() {
        super.onCreate()
        startupStarted = android.os.SystemClock.uptimeMillis()
        // First, so a crash anywhere below is caught and the log covers the whole launch.
        com.music.bitchord.data.AppLog.install(this)
        startupMark("com.music.bitchord.data.AppLog.install")
        AndroidStreamHooks.installEarly()
        startupMark("AndroidStreamHooks.installEarly")
        // BitChord Connect: the desktop app on the same network finds this phone while the
        // process is up (only once turned on). Keys are read lazily off disk here.
        com.music.bitchord.connect.LanConnect.init(this)
        // The shared data layer (lyrics, the YouTube Music client) logs to logcat on every
        // build, so the in-app log (Settings → Logs) has what happened there too.
        DebugLog.sink = DebugLog.Sink { level, tag, message, error ->
            when (level) {
                'D' -> android.util.Log.d(tag, message, error)
                'I' -> android.util.Log.i(tag, message, error)
                'W' -> android.util.Log.w(tag, message, error)
                else -> android.util.Log.e(tag, message, error)
            }
        }
        // Compose re-votes the window's frame rate from dispatchDraw on every
        // frame (API 35+), and Samsung's View logs each vote together with a
        // stack walk of its caller: measured on an S22, 8,000 lines in two
        // minutes, two stack traces built on the main thread per frame. The app
        // asks for its refresh rate itself (MainActivity.applyPerformanceMode),
        // so those votes buy nothing — and they kept resetting that request.
        // The flag moved between Compose versions, so it is set where it exists.
        runCatching {
            ComposeUiFlags::class.java.getDeclaredField("isAdaptiveRefreshRateEnabled").apply { isAccessible = true }
                .setBoolean(ComposeUiFlags, false)
        }
        // The Spotify library and import live in the shared module; the tokens are the WebView's.
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            SpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, SpotifyToken.clientToken()) }
        }
        // The per-app language picker, which YouTube Music's `hl` follows.
        // Full tag (zh-Hant / zh-Hans preserved); Innertube maps to hl/gl.
        Innertube.appLanguage = { AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag() }
        migrateScriptOnlyAppLocale()
        startupMark("migrateScriptOnlyAppLocale")
        // PlaybackService shares this process, so seeding the cookie here means
        // stream resolution is authenticated from the first play onwards.
        authStore = AuthStore(this)
        startupMark("AuthStore")
        com.music.bitchord.data.discord.SuperProperties.init(this)
        // Opened off the main thread, alongside everything below: none of these
        // reads a setting or the session, and between them they are the slowest
        // opens at startup — SourceRegistry's encrypted store most of all.
        // Started only once [AuthStore] exists, because both encrypted stores
        // share one keystore master key and a first launch must not have two
        // threads racing to create it. Joined before onCreate returns, so
        // nothing that runs after startup can see any of them half open.
        val backgroundInit = thread(name = "startup-init") {
            // Two Keystore-backed stores (~500 ms on the owner's phone); nothing reads them
            // before the first search or stream, so they open here rather than before the
            // first frame. Its fields are volatile and every reader handles "not yet".
            com.music.bitchord.data.sources.addon.AddonAuth.init(this)
            SourceRegistry.init(this)
            AndroidStreamHooks.initInnerTubeX(this)
            // Its own directory: canvas clips are looping video, not audio, and
            // belong in a cache AudioCache's own limit and eviction policy were
            // never sized for. See CanvasCache's doc for why this one exists at
            // all — it is the fix for canvas clips re-fetching the same few
            // seconds of video from the network on every loop.
            CanvasCache.init(this)
        }
        // Migration-safe: an old single cookie becomes the first encrypted
        // session, while newer installs restore the profile the listener chose.
        val restoredSession = authStore.activeSession
        if (restoredSession != null && authStore.activeAccountId == null) {
            authStore.select(restoredSession.accountId, restoredSession.activeProfileId)
        }
        authStore.cookie = restoredSession?.cookie
        Innertube.cookie = restoredSession?.cookie
        // Which account that cookie actually acts as. Read here rather than on
        // demand so the answer is usually in hand before the first request needs
        // it: a play registered under the wrong account is indistinguishable, to
        // the listener, from one that was never registered at all. Fire and
        // forget — every caller works without it, just less precisely.
        if (restoredSession != null) {
            // After the cookie, never before: setting the cookie clears any
            // channel the last session was acting as, so restoring the choice
            // first would restore it into the value about to be wiped.
            restoredSession.profiles.firstOrNull { it.profileId == restoredSession.activeProfileId }
                ?.let { Innertube.selectChannel(it.pageId, it.dataSyncId, it.authUser) }
            CoroutineScope(Dispatchers.IO).launch { Innertube.ensureSessionScope() }
        }
        com.music.bitchord.data.LowRam.init(this)
        startupMark("com.music.bitchord.data.LowRam.init")
        // After LowRam: a device short of memory starts with the light effects.
        com.music.bitchord.data.PerformanceProfile.init(this)
        startupMark("com.music.bitchord.data.PerformanceProfile.init")
        AppSettings.init(this, authStore)
        startupMark("AppSettings.init")
        // The settings that most change how playback behaves, once per launch.
        runCatching {
            com.music.bitchord.data.AppLog.state(
                "settings: automix=${AppSettings.smartFadeEnabled.value} " +
                    "analysis=${AppSettings.automixPerformanceMode.value} " +
                    "output=${AppSettings.outputPcmMode.value} " +
                    "quality=${AppSettings.effectiveAudioQuality} " +
                    "autoplay=${AppSettings.autoplay.value}",
            )
        }
        watchNetworkChanges()
        startupMark("watchNetworkChanges")
        com.music.bitchord.data.Connectivity.install(this)
        startupMark("com.music.bitchord.data.Connectivity.install")
        // The durable scrobble queue: it has to be open before the first listen
        // can be accepted, and delivery starts from the flush below.
        ScrobbleRetry.install(this)
        // After AppSettings: fetches Automix's models as soon as Automix is on,
        // rather than waiting for the first song it would mix.
        com.music.bitchord.playback.karaoke.KaraokeDevice.install(this)
        com.music.bitchord.playback.smart.AutomixModels.install(this)
        // Before anything resolves a track: an addon with `checkValidLossless`
        // is gated on this, and the gate reads "no" until it has looked.
        com.music.bitchord.playback.audio.LosslessOutput.init(this)
        startupMark("com.music.bitchord.playback.audio.LosslessOutput")
        // Restores a party this device is still a member of, so a process death
        // mid-session is something the rest of the party never sees. The socket
        // and the clock offset are not restored — both are re-established on
        // the next connect, which is the only way to be sure they are current.
        ListenTogether.init(this)
        startupMark("ListenTogether.init")
        SearchHistory.init(this)
        startupMark("SearchHistory.init")
        LastPlayed.init(this)
        startupMark("LastPlayed.init")
        BoundedContextPersistence.init(this)
        startupMark("BoundedContextPersistence.init")
        com.music.bitchord.playback.PartyPersonalQueueStash.init(this)
        startupMark("com.music.bitchord.playback.PartyPersonalQueueSt")
        // Which tracks the listener has reverted to YouTube's own upload. Read
        // by [Song.toMediaItem], so it has to be open before the restart
        // snapshot below is turned back into queue items.
        OriginalVersion.init(this)
        // What's already saved to Downloads, and the playlist sync that reads
        // it. Both parsed on their own thread: [Downloads.init] decodes three
        // JSON blobs whose size follows the size of someone's download library,
        // and doing that between process start and the first frame is a cost
        // that only grows with use.
        //
        // Started here rather than in [backgroundInit] because PlaylistSync
        // reads a setting as well as the record, so it has to follow
        // [AppSettings.init] above; joined below, so everything after startup —
        // including the orphan reclamation, which treats the record as its list
        // of live files — still sees a fully loaded one.
        val recordInit = thread(name = "startup-records") {
            Downloads.init(this)
        }
        // The device's own listening record. Opened here rather than in
        // PlaybackService because the Replay page reads it from the UI side and
        // both live in this process — one owner, one directory.
        ListeningStats.init(this)
        startupMark("ListeningStats.init")
        // After AppSettings, whose switch decides whether half of it runs.
        ArtistFacts.init(this)
        startupMark("ArtistFacts.init")
        // One cache directory can only be opened once per process, and
        // PlaybackService shares this one — so it's opened here, not there.
        AudioCache.init(this)
        startupMark("AudioCache.init")
        // The offscreen WebView that mints a Spotify access token from the
        // listener's own session cookie needs a Context, and nothing in the
        // suspend call chain that reaches it (a track's canvas lookup) has
        // one to hand — see SpotifyToken's doc for why.
        SpotifyToken.init(this)
        startupMark("SpotifyToken.init")
        // A sideloaded update is just a new APK over the old one, so app data
        // survives it untouched. The image cache used to be wiped here on the
        // first launch of a higher versionCode; it holds the servers' own bytes,
        // which no build changes the format of, and wiping it made every cover
        // download again after each update (and go blank if that launch was
        // offline). Only the in-memory copy is dropped now.
        //
        // The song cache is deliberately *not* wiped here any more. It is the
        // Cached songs folder and what plays offline, and clearing it on every
        // update is what made the whole folder disappear overnight whenever a
        // new build was installed. A build that really does change its keys or
        // its bytes says so through AudioCache's own cache format instead.
        if (AppSettings.consumeVersionUpdate(BuildConfig.VERSION_CODE)) {
            SingletonImageLoader.get(this).let { loader ->
                loader.memoryCache?.clear()
            }
        }
        recordInit.join()
        // Deliberately still on the main thread: init registers a lifecycle
        // observer, and Android refuses addObserver off it. The join above is
        // what lets it read a record that is already loaded rather than racing
        // the decode.
        PlaylistSync.init(this)
        // Before anything could run a scheduled backup: its worker reads the
        // account and the schedule this loads.
        com.music.bitchord.data.backup.DriveBackup.init(this)
        // Initialize LastFM with saved settings if available
        // The public "apps open right now" count; see Presence.
        com.music.bitchord.data.presence.AndroidPresence.install(this)
        startupMark("com.music.bitchord.data.presence.AndroidPresence")
        backgroundInit.join()
        startupMark("background init joined")
        android.util.Log.i("Sonder", "startup: Application.onCreate took ${android.os.SystemClock.uptimeMillis() - startupStarted}ms")
        // Offline packages no record points at are reclaimed away from the
        // startup path: a save interrupted by process death, or a re-download
        // whose directory moved, leaves the whole package — segments, lyrics
        // and cover — with nothing that will ever read it. Deliberately after
        // [Downloads.init] (the record is the reference) and off the joined
        // thread, because deleting files is not something the first frame should
        // wait for, and the age guard means nothing in flight can match.
        CoroutineScope(Dispatchers.IO).launch {
            Downloads.reclaimOrphanedPackages(this@BitChordApplication)
            // Before the sweep, so a cover saved now is already referenced by its record.
            runCatching { Downloads.backfillArtwork(this@BitChordApplication) }
            Downloads.reclaimOrphanedArtwork(this@BitChordApplication)
        }
        // Listens queued before the app was killed go out now rather than
        // waiting for the next play to trigger a flush. Off the joined thread:
        // a service that is slow to answer must not delay the first frame.
        // Last.fm builds its HTTP client when configured (~290 ms on the owner's phone), so it is
        // set up off the main thread, and the queued listens go out once it is.
        thread(name = "startup-scrobbling") {
            initLastfm()
            ScrobbleRetry.flushAsync()
        }
    }

    /**
     * Coil's own transport, separate from [Http][com.music.bitchord.data.Http]'s
     * playback-tuned client.
     *
     * Wikimedia (which serves signature art) answers generic clients with
     * HTTP 403 under its User-Agent policy, so every image request carries an
     * identifying agent. Anything else falls through to Coil's own fetchers.
     */
    /**
     * When the phone moves to another network (or loses one), idle connections made on the
     * old one are dropped and a failed account-session read may be retried at once. Before,
     * those dead connections were reused until the app was force-stopped, which is what made
     * Home, artist pages and search hang after the phone slept or switched Wi-Fi and data.
     */
    private fun watchNetworkChanges() {
        val manager = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            private var current: android.net.Network? = null

            override fun onAvailable(network: android.net.Network) {
                // The first call only reports the network the app started on.
                if (current != null && current != network) reset()
                current = network
            }

            override fun onLost(network: android.net.Network) {
                if (network == current) {
                    current = null
                    reset()
                }
            }

            private fun reset() {
                com.music.bitchord.data.Http.onNetworkChanged()
                Innertube.onNetworkChanged()
            }
        }
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    private val coilHttpClient: OkHttpClient by lazy {
        // Artwork follows the same proxy route as the music it illustrates.
        // The transport client, since WebDAV covers carry their credential
        // per request (WebDavCoilAuth); and a dispatcher of its own, as
        // before, so a screen of artwork never queues audio requests.
        Http.transportClient.newBuilder()
            .dispatcher(okhttp3.Dispatcher())
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "BitChord/${BuildConfig.VERSION_NAME} (Android; +https://github.com/TeamBitChord/BitChord)",
                        )
                        .build(),
                )
            }
            .build()
    }

    /**
     * Artwork loading, which was previously left entirely on Coil's defaults.
     *
     * The defaults aren't unreasonable, but the disk cache is sized at 2% of
     * free space — which on a full phone is the 10MB floor, a few screens of
     * covers, and covers are exactly the thing worth still having tomorrow.
     * Naming a directory alongside it keeps that cache somewhere identifiable
     * rather than in the process's temp dir.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            // Covers on the WebDAV server need the credential or every one
            // of them 401s — which reads as "this track has no artwork".
            // Coil's own transport never sees Http.client's interceptor, so
            // the header is attached per request instead. See WebDavCoilAuth.
            .components {
                // A downloaded song's cover from its saved copy, at any size, online or not.
                add(com.music.bitchord.data.DownloadedArtwork())
                // Offline: the same cover at another size from the image cache.
                add(com.music.bitchord.data.OfflineArtworkFallback())
                add(WebDavCoilAuth())
                // A larger YouTube cover than the video has 404s; this
                // falls back to the size every video has. See the class.
                add(YouTubeThumbnailFallback())
                // Covers filed on the SMB share; anything else falls
                // through to Coil's own fetchers. See SmbCoverFetcher.
                add(SmbCoverFetcher.Factory())
                // Artist signatures are usually SVG, which Coil can't
                // decode without this. See ArtistSignatureRepository.
                add(SvgDecoder.Factory())
                // Wikimedia 403s Coil's default client; see [coilHttpClient].
                add(OkHttpNetworkFetcherFactory(callFactory = { coilHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, if (com.music.bitchord.data.LowRam.active) 0.10 else 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    // Settings → Storage → Image cache limit. Read straight from the stored
                    // preference: the loader is built before the UI's preferences are loaded.
                    .maxSizeBytes(com.music.bitchord.ui.glow.GlowPrefs.storedImageCacheBytes(context))
                    .build()
            }
            // Covers arriving with a hard cut read as the list flickering as
            // it scrolls; a short fade reads as them developing.
            .crossfade(if (com.music.bitchord.data.LowRam.active) 0 else 200)
            // A 1 GB TV has four slow cores shared with the UI and the player: two pictures decoded
            // at a time keeps scrolling and playback smooth, and caps the memory a screen full
            // of covers takes while it fills in.
            .apply {
                if (com.music.bitchord.data.LowRam.active) {
                    bitmapFactoryMaxParallelism(2)
                }
            }
            .allowHardware(!emulatedGpu)
            .build()

    /**
     * Whether graphics here go through an emulator's GL translator rather than
     * a real GPU driver — see [newImageLoader].
     *
     * On BlueStacks (Android 9) uploading a hardware bitmap aborts the whole
     * process: the renderer turns a cover into a texture, the translator
     * answers GL_INVALID_ENUM, and hwui's own error check kills the app —
     * `glGenTextures error! GL_INVALID_ENUM`, from RenderThread, each time the
     * app came back to the foreground with a 640px cover to decode. Covers in
     * ordinary bitmaps never take that path.
     *
     * Asked of the driver on disk rather than of build properties, because
     * emulators spoof those — BlueStacks reports itself as a Qualcomm Galaxy
     * S22. `libEGL_emulation` is the AOSP emulator's translator, which no
     * phone ships.
     */
    private val emulatedGpu: Boolean by lazy {
        listOf("/vendor/lib64", "/vendor/lib", "/system/lib64", "/system/lib")
            .any { java.io.File("$it/egl/libEGL_emulation.so").exists() }
    }

    private var startupStarted = 0L
    private var startupLast = 0L

    /**
     * Logs a startup step that took 15 ms or more (tag `Sonder`, "startup: …"), so a field log
     * shows which part of launch is slow on that phone.
     */
    private fun startupMark(step: String) {
        val now = android.os.SystemClock.uptimeMillis()
        val since = now - (if (startupLast == 0L) startupStarted else startupLast)
        startupLast = now
        if (since >= 15) android.util.Log.i("Sonder", "startup: $step ${since}ms")
    }

    private fun initLastfm() {
        val sessionKey = AppSettings.lastfmSessionKey.value
        if (sessionKey.isBlank()) return
        val endpoint = AppSettings.lastfmEndpoint.value.ifBlank { LastFM.DEFAULT_API_ENDPOINT }
        val apiKey = AppSettings.lastfmApiKey.value.trim()
        val secret = AppSettings.lastfmSecret.value.trim()
        if (apiKey.isBlank() || secret.isBlank()) return
        LastFM.configure(
            endpoint = endpoint,
            apiKey = apiKey,
            secret = secret,
            sessionKey = sessionKey,
        )
    }

    companion object {
        lateinit var authStore: AuthStore
            private set

        /**
         * One-time move from region-less script tags to regional ones.
         *
         * Early builds of the Simplified/Traditional picker stored `zh-Hant` /
         * `zh-Hans`. Android Views resolve those (script qualifiers), but the
         * shared Compose resources only match language + region — so Settings
         * read Traditional while the player read Simplified. Regional tags
         * match on both systems. Bare `zh` is left alone: it historically
         * meant Simplified.
         */
        private fun migrateScriptOnlyAppLocale() {
            val current = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            val replacement = when (current) {
                "zh-Hant" -> "zh-TW"
                "zh-Hans" -> "zh-CN"
                else -> return
            }
            AppCompatDelegate.setApplicationLocales(
                androidx.core.os.LocaleListCompat.forLanguageTags(replacement),
            )
        }
    }
}

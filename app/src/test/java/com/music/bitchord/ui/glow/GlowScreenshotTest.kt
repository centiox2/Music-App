package com.music.bitchord.ui.glow

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.playback.PlaybackService
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.ui.MainViewModel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import java.io.File

/**
 * Renders the real app — real view model, real YouTube Music responses — to
 * PNGs for eyeballing against the design. Not an assertion suite, and it
 * needs the network, so it only runs when asked:
 * `GLOW_SHOTS=/some/dir ./gradlew :app:testDevDebugUnitTest --tests '*GlowScreenshotTest*'`
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class GlowScreenshotTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var song = Song(
        videoId = "kJQP7kiw5Fk",
        title = "Despacito",
        artist = "Luis Fonsi",
        thumbnailUrl = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
        durationText = "4:42",
        albumName = "VIDA",
        playbackSource = "Quick picks",
    )

    private var lastPlayer: PlayerState? = null

    private fun launch(playing: Boolean = false, light: Boolean = false, positionMs: Long = 0L, route: Route? = null, paused: Boolean = false, durationMs: Long = 282_000L, queue: List<Song> = listOf(song), queueIndex: Int = 0) {
        assumeTrue("Set GLOW_SHOTS to render screenshots", System.getenv("GLOW_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        // Robolectric has no native ImageDecoder, so covers never decoded; BitmapFactory does.
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(app).components { add(coil3.decode.BitmapFactoryDecoder.Factory()) }.build())
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, caps)
        AppSettings.setOnboardingComplete()
        // Still frames: the liquid background never stops moving otherwise, and Compose never idles.
        AppSettings.setReduceAnimation(true)
        AppSettings.setThemeMode(if (light) ThemeMode.LIGHT else ThemeMode.DARK)
        GlowPrefs.init(app)
        GlowPrefs.setNotificationsAsked()
        val player = if (playing) {
            PlayerState(song = queue[queueIndex], isPlaying = !paused, durationMs = durationMs, queue = queue, queueIndex = queueIndex)
                .also { it.position.report(positionMs); lastPlayer = it }
        } else {
            null
        }
        rule.setContent { GlowTheme { GlowApp(playerOverride = player, startRoute = route) } }
        settle(24)
    }

    private fun settle(halfSeconds: Int = 6) {
        repeat(halfSeconds) {
            rule.mainClock.advanceTimeBy(500)
            Thread.sleep(500)
        }
    }

    private fun vm() = ViewModelProvider(rule.activity)[MainViewModel::class.java]

    private fun click(text: String) {
        val matcher = hasText(text) or hasContentDescription(text)
        rule.waitUntil(20_000) { rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodes(matcher)[0].performClick()
        settle()
    }

    private fun shot(name: String) {
        val dir = File(System.getenv("GLOW_SHOTS")!!).apply { mkdirs() }
        val view = rule.activity.window.decorView
        // Force a fresh frame so the picture isn't the one before the last action.
        repeat(3) {
            rule.runOnUiThread { view.invalidate() }
            rule.mainClock.advanceTimeByFrame()
            Thread.sleep(150)
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The lock screen player, playing and paused, with a real cover. */
    @Test
    fun lockScreen() {
        assumeTrue("Set GLOW_SHOTS to render screenshots", System.getenv("GLOW_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(app).components { add(coil3.decode.BitmapFactoryDecoder.Factory()) }.build())
        AppSettings.setReduceAnimation(true)
        GlowPrefs.init(app)
        var playing by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent {
            com.music.bitchord.ui.lockscreen.LockScreenTheme {
                com.music.bitchord.ui.lockscreen.LockScreenContent(
                    song = song,
                    playing = playing,
                    positionMs = 25_000L,
                    durationMs = 346_000L,
                    hasNext = true,
                    onPrevious = {}, onPlayPause = {}, onNext = {}, onSeek = {},
                    unlockCancels = 0, onUnlock = {},
                    quickActions = true, torchAvailable = true, torchOn = false,
                    onToggleTorch = {}, onOpenApp = {},
                )
            }
        }
        settle(16)
        shot("lock-playing")
        playing = false
        settle(4)
        shot("lock-paused")
    }

    @Test
    fun home() {
        launch(playing = true)
        shot("01-home")
    }

    @Test
    fun player() {
        launch(playing = true)
        click("Despacito")
        shot("02-player")
        click("Up next")
        shot("04-up-next")
        // Last: while lyrics play, their frame loop keeps Compose from ever idling.
        click("Lyrics")
        settle(10)
        shot("03-lyrics")
    }

    @Test
    fun queueFull() {
        val titles = listOf("Shape of You" to "Ed Sheeran", "Despacito" to "Luis Fonsi", "Blinding Lights" to "The Weeknd",
            "Levitating" to "Dua Lipa", "Bad Guy" to "Billie Eilish", "Stay" to "The Kid LAROI, Justin Bieber",
            "Heat Waves" to "Glass Animals", "As It Was" to "Harry Styles", "Peaches" to "Justin Bieber")
        val tiers = listOf(com.music.bitchord.data.model.QueueTier.CONTEXT, com.music.bitchord.data.model.QueueTier.CONTEXT,
            com.music.bitchord.data.model.QueueTier.USER_QUEUE, com.music.bitchord.data.model.QueueTier.USER_QUEUE,
            com.music.bitchord.data.model.QueueTier.CONTEXT, com.music.bitchord.data.model.QueueTier.CONTEXT,
            com.music.bitchord.data.model.QueueTier.AUTOPLAY, com.music.bitchord.data.model.QueueTier.AUTOPLAY, com.music.bitchord.data.model.QueueTier.AUTOPLAY)
        val q = titles.mapIndexed { i, (t, a) -> song.copy(videoId = "id$i", title = t, artist = a, queueEntryId = "e$i", durationText = "3:2$i", queueTier = tiers[i]) }
        launch(playing = true, queue = q, queueIndex = 1)
        click("Despacito")
        click("Up next")
        settle(8)
        shot("05-queue")
    }

    /** Frame by frame through a pane switch and back, to catch what happens mid-transition. */
    @Test
    fun paneSwitchFrames() {
        launch(playing = true, light = true)
        // A plain page, so the shadow can be seen.
        GlowPrefs.setLiquidBackground(false)
        click("Despacito")
        val matcher = hasContentDescription("Up next")
        // How much darker it is just left of the cover than at the screen edge: the side shadow.
        fun sideShadow(b: Bitmap): Int {
            fun lum(x: Int) = b.getPixel(x, b.height * 4 / 10).let { (android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it)) / 3 }
            return lum(5) - lum(40)
        }
        fun frames(prefix: String): List<Int> {
            rule.mainClock.autoAdvance = false
            rule.onAllNodes(matcher)[0].performClick()
            val shadows = (0 until 14).map { i ->
                rule.mainClock.advanceTimeBy(20)
                sideShadow(shotNow("%s-%02d".format(prefix, i)))
            }
            rule.mainClock.autoAdvance = true
            settle(4)
            return shadows
        }
        val out = frames("pf-to-queue")
        val back = frames("pf-to-player")
        // The side shadow fades with the cover; it must not vanish the moment a switch starts
        // (it was clipped off for the whole transition).
        val rest = out.first()
        assertTrue("side shadow at rest: $out", rest > 6)
        assertTrue("side shadow cut off leaving the player: $out", out[2] > rest / 2)
        assertTrue("side shadow cut off returning to the player: $back", back[4] > rest / 2)
        GlowPrefs.setLiquidBackground(true)
    }

    private fun shotNow(name: String): Bitmap {
        val dir = File(System.getenv("GLOW_SHOTS")!!).apply { mkdirs() }
        val view = rule.activity.window.decorView
        rule.runOnUiThread { view.invalidate() }
        rule.waitForIdle()
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    /** A switch must end with only the new pane on screen (the old one once stayed, drawn over it). */
    @Test
    fun paneSwitchSettles() {
        launch(playing = true)
        click("Despacito")
        // The big cover is the only image labelled with the song's title.
        fun coverShown() = rule.onAllNodes(hasContentDescription("Despacito")).fetchSemanticsNodes().isNotEmpty()
        assertTrue("cover missing on the player", coverShown())
        rule.onAllNodes(hasContentDescription("Up next"))[0].performClick()
        settle(4)
        // Drawn with the clock held so the frame is current (shot() can catch the one before).
        rule.mainClock.autoAdvance = false
        rule.mainClock.advanceTimeBy(500)
        shotNow("pss-queue")
        rule.mainClock.autoAdvance = true
        assertTrue("player pane still on screen after switching to Up next", !coverShown())
        rule.onAllNodes(hasContentDescription("Up next"))[0].performClick()
        settle(4)
        assertTrue("cover missing after switching back", coverShown())
        rule.onAllNodes(hasContentDescription("Lyrics"))[0].performClick()
        settle(4)
        assertTrue("player pane still on screen after switching to Lyrics", !coverShown())
    }

    /** Swiping the mini player away stops playback and empties the queue; the app must survive it. */
    @Test
    fun miniPlayerSwipeAwayEmptiesQueue() {
        assumeTrue(System.getenv("GLOW_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        AppSettings.setOnboardingComplete()
        AppSettings.setReduceAnimation(true)
        GlowPrefs.init(app)
        GlowPrefs.setNotificationsAsked()
        val playing = PlayerState(song = song, isPlaying = true, durationMs = 282_000L, queue = listOf(song), queueIndex = 0)
        var current by androidx.compose.runtime.mutableStateOf<PlayerState?>(playing)
        rule.setContent { GlowTheme { GlowApp(playerOverride = current) } }
        settle(12)
        // Drag the mini player down past its threshold.
        rule.onAllNodes(hasText("Despacito"))[0].performTouchInput {
            down(center)
            repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(0f, 30f)) }
            up()
        }
        // What stop() + clearMediaItems() leaves behind: nothing playing, no queue.
        current = PlayerState()
        settle(6)
        shot("mini-swiped-away")
        // Still alive, on Home.
        assertTrue(rule.onAllNodes(hasText("Despacito")).fetchSemanticsNodes().isEmpty())
    }

    /**
     * The crash from the field: the queue emptied while the player was on screen (or on its
     * way out) left the player's box 0 tall, and 0 / 0 gave its rounded corners NaN.
     */
    @Test
    fun queueEmptiedWithThePlayerOpen() {
        assumeTrue(System.getenv("GLOW_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).declareComponentUnbindable(ComponentName(app, PlaybackService::class.java))
        AppSettings.setOnboardingComplete()
        AppSettings.setReduceAnimation(true)
        GlowPrefs.init(app)
        GlowPrefs.setNotificationsAsked()
        val playing = PlayerState(song = song, isPlaying = true, durationMs = 282_000L, queue = listOf(song), queueIndex = 0)
        var current by androidx.compose.runtime.mutableStateOf<PlayerState?>(playing)
        rule.setContent { GlowTheme { GlowApp(playerOverride = current) } }
        settle(12)
        click("Despacito")
        current = PlayerState()
        settle(6)
        shot("player-queue-emptied")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsLogs() {
        launch(playing = true, route = Route.SettingsLogs)
        shot("38-settings-logs")
    }

    @Test
    fun songMenu() {
        launch(playing = true)
        click("Despacito")
        click("More options")
        shot("05-song-menu")
    }

    @Test
    fun lyrics() {
        launch(playing = true, positionMs = 62_000L)
        val player = lastPlayer!!
        click("Despacito")
        click("Lyrics")
        settle(12)
        shot("03b-lyrics-mid-song")
        player.position.report(66_400L)
        settle(4)
        shot("03c-lyrics-later")
    }

    @Test
    fun search() {
        launch(playing = true)
        click("Search")
        settle(8)
        shot("07-search")
        vm().searchFor("daft punk")
        settle(14)
        shot("08-search-results")
    }

    @Test
    fun artist() {
        launch(playing = true)
        click("Search")
        vm().searchFor("daft punk")
        settle(14)
        click("Daft Punk")
        settle(16)
        shot("12-artist")
    }

    @Test
    fun library() {
        launch(playing = true)
        click("Library")
        shot("10-library-signed-out")
    }

    @Test
    fun settings() {
        launch(playing = true)
        click("Account and settings")
        shot("15-settings")
        click("Equalizer & audio")
        shot("13-equalizer")
    }

    @Test
    fun wordSync() {
        song = Song(videoId = "fHI8X4OXluQ", title = "Blinding Lights", artist = "The Weeknd", thumbnailUrl = "https://i.ytimg.com/vi/fHI8X4OXluQ/hqdefault.jpg", durationText = "3:20")
        launch(playing = true, positionMs = 30_600L, paused = true, durationMs = 200_000L)
        click("Blinding Lights")
        click("Lyrics")
        settle(30)
        shot("75-word-sync")
    }

    @Test
    fun meshAccuracy() {
        assumeTrue(System.getenv("GLOW_SHOTS") != null)
        GlowPrefs.init(RuntimeEnvironment.getApplication())
        rule.setContent {
            GlowTheme {
                androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxSize()) {
                    GlowMesh(
                        CoverPalette(listOf(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color(0xFFD01010)), listOf(0.9f, 0.1f)),
                        androidx.compose.ui.Modifier.weight(1f), moving = false,
                    )
                    GlowMesh(
                        CoverPalette(
                            listOf(androidx.compose.ui.graphics.Color(0xFF1F3A5F), androidx.compose.ui.graphics.Color(0xFFF2A541), androidx.compose.ui.graphics.Color.White),
                            listOf(0.6f, 0.3f, 0.1f),
                        ),
                        androidx.compose.ui.Modifier.weight(1f), moving = false,
                    )
                }
            }
        }
        settle(4)
        shot("85-mesh")
    }

    @Test
    fun homeLate() {
        launch(playing = true)
        shot("80-home-a")
        settle(10)
        shot("80-home-b")
        rule.onRoot().performTouchInput { swipeUp() }
        settle(6)
        shot("80-home-c")
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(3)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsPlaybackOptions() {
        launch(playing = true, route = Route.SettingsPlaybackOptions)
        shot("61-playback")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsTranslation() {
        launch(playing = true, route = Route.SettingsTranslation)
        shot("62-translation")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsPrivacy() {
        launch(playing = true, route = Route.SettingsPrivacy)
        shot("63-privacy")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsBackup() {
        launch(playing = true, route = Route.SettingsBackup)
        shot("64-backup")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsLyrics() {
        launch(playing = true, route = Route.SettingsLyrics)
        shot("65-lyrics-sources")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsTheme() {
        launch(playing = true, route = Route.SettingsTheme)
        shot("66-theme")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsLastFm() {
        launch(playing = true, route = Route.SettingsLastFm)
        shot("67-scrobbling")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettingsStorage() {
        launch(playing = true, route = Route.SettingsStorage)
        shot("68-storage")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun pageSettings() {
        launch(playing = true, route = Route.Settings)
        shot("60-settings-tall")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun redesignedSettings() {
        launch(playing = true, route = Route.Settings)
        shot("80-settings-home")
        listOf(
            "Appearance" to "81-appearance", "Playback & audio" to "82-playback",
        ).forEach { (row, name) ->
            click(row)
            settle(4)
            shot(name)
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            settle(4)
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun lyricsSettingsPages() {
        launch(playing = true, route = Route.SettingsLyrics)
        shot("83-lyrics-settings")
        click("Sources")
        settle(4)
        shot("84-lyrics-sources")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w400dp-h1900dp-xhdpi")
    fun librarySettings() {
        launch(playing = true, route = Route.SettingsStorage)
        shot("85-library-downloads")
    }

    @Test
    fun metrolistLyricsPane() {
        launch(playing = true, paused = true, positionMs = 62_000L) // paused: the lyrics clock runs every frame while playing, so Compose never idles
        click("Despacito")
        click("Lyrics")
        settle(20)
        shot("86-lyrics-pane")
        click("More options")
        settle(6)
        // The lyrics menu in Sonder's design: three tiles, then the rows.
        listOf("Edit", "Refetch", "Sources", "Translate", "Romanize", "Timing for this song", "Copy lyrics").forEach { label ->
            rule.waitUntil(10_000) { rule.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
        click("Sources")
        settle(4)
        click("Search every source")
        // Real sources answer; at least one word-by-word result for Despacito.
        rule.waitUntil(40_000) { rule.onAllNodes(hasText("Word by word"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun lyricsTranslated() {
        val settings = com.metrolist.shared.settings.Settings.shared
        settings.lyricsAiTranslationEnabled = true
        settings.lyricsShowTranslations = true
        settings.lyricsAiTargetLanguage = "en"
        try {
            launch(playing = true, positionMs = 62_000L)
            click("Despacito")
            click("Lyrics")
            settle(16)
            shot("70-lyrics-translated")
            settle(12)
            shot("70b-lyrics-translated")
        } finally {
            settings.lyricsShowTranslations = false
            settings.lyricsAiTranslationEnabled = false
        }
    }

    @Test
    fun light() {
        launch(playing = true, light = true)
        shot("45-light-home")
        click("Despacito")
        shot("46-light-player")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w1180dp-h820dp-land-xhdpi")
    fun tablet() {
        launch(playing = true)
        shot("49-tablet-home")
        click("Despacito")
        settle(10)
        shot("49-tablet-player")
        settle(6)
        shot("49-tablet-player")
    }

    @Test
    fun launcherIcon() {
        assumeTrue(System.getenv("GLOW_SHOTS") != null)
        val app = RuntimeEnvironment.getApplication()
        val icon = app.getDrawable(com.music.bitchord.R.mipmap.ic_launcher)!!
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 432, 432)
        icon.draw(Canvas(bitmap))
        File(File(System.getenv("GLOW_SHOTS")!!).apply { mkdirs() }, "00-icon.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}

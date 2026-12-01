package com.metrolist.shared

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.api.lyrics.lyricsTimingKind
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsTimingKind
import com.metrolist.shared.repository.SonderLyricsRepository
import com.metrolist.shared.settings.Settings
import com.music.bitchord.ui.glow.lyrics.toLyricLines
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@ConscryptMode(ConscryptMode.Mode.OFF)
class MetrolistLyricsPortTest {
    private val richSync = """
        [00:01.00]<00:01.00>Hello <00:01.50>there<00:02.00>
        [00:02.20]{bg}<00:02.20>(oh <00:02.60>yes)<00:03.00>
        [00:03.50]<00:03.50>Second <00:04.10>line<00:05.00>
    """.trimIndent()

    @Test
    fun richSyncLrcParsesIntoWordTimedLines() {
        val entries = LyricsUtils.parseLyrics(richSync)
        assertEquals(LyricsTimingKind.WORD_SYNCED, lyricsTimingKind(entries))
        val hello = entries.first { it.text.startsWith("Hello") }
        assertEquals(1000L, hello.time)
        assertEquals(listOf("Hello", "there"), hello.words!!.map { it.text.trim() })
        assertEquals(1.5, hello.words!![1].startTime, 0.001)
    }

    @Test
    fun metrolistLinesMapBackToSondersModel() {
        val lines = LyricsUtils.parseLyrics(richSync).toLyricLines()
        val main = lines.filter { it.text.isNotBlank() }
        assertEquals(listOf("Hello there", "Second line"), main.map { it.text.trim() })
        assertEquals(1500L, main[0].words[1].startMs)
    }

    @Test
    fun providerOrderFallsBackToMetrolistsDefault() {
        assertEquals(LyricsProvider.userConfigurable, LyricsProvider.parseUserOrderFromStoredCsv(""))
        assertEquals(LyricsProvider.userConfigurable.toSet(), LyricsProvider.parseEnabledFromStoredCsv(""))
        assertTrue(LyricsProvider.parseEnabledFromStoredCsv("NONE").isEmpty())
        val fetch = LyricsProvider.preferredProvidersForFetch(listOf(LyricsProvider.LRCLIB, LyricsProvider.KUGOU), setOf(LyricsProvider.LRCLIB), true)
        assertEquals(listOf(LyricsProvider.LRCLIB, LyricsProvider.YOUTUBESUBTITLE, LyricsProvider.YOUTUBE), fetch)
    }

    @Test
    fun settingsPersist() {
        val app = RuntimeEnvironment.getApplication()
        Settings.init(app)
        Settings.shared.lyricsAnimationStyle = "Braccato"
        Settings.shared.lyricsTextSize = 28f
        val prefs = app.getSharedPreferences("metrolist_lyrics", android.content.Context.MODE_PRIVATE)
        assertEquals("Braccato", prefs.getString("lyrics_animation_style", null))
        assertEquals(28f, prefs.getFloat("lyrics_text_size", 0f))
        Settings.shared.resetLyrics()
        assertEquals("Apple", Settings.shared.lyricsAnimationStyle)
    }

    /**
     * Opt-in (LYRICS_LIVE=1): asks each ported source for a well-known song and reports what came
     * back. Needs the network.
     */
    @Test
    fun liveProviders() {
        assumeTrue(System.getenv("LYRICS_LIVE") != null)
        val app = RuntimeEnvironment.getApplication()
        Settings.init(app)
        SonderLyricsRepository.init(app)
        val report = StringBuilder()
        var found = 0
        for (provider in LyricsProvider.userConfigurable + LyricsProvider.afterUserLyricsFallbacks) {
            val result = runCatching {
                runBlocking {
                    SonderLyricsRepository.client.getLyrics(
                        "Blinding Lights", "The Weeknd", 200_000L, "After Hours", "4NRXx6U8ABQ", provider,
                    )
                }
            }
            val lyrics = result.getOrNull()
            val entries = lyrics?.let { LyricsUtils.parseMlxDocument(it.lyrics)?.lines ?: LyricsUtils.parseLyrics(it.lyrics) }.orEmpty()
            if (entries.any { it.text.isNotBlank() }) found++
            report.appendLine(
                "$provider: " + when {
                    result.isFailure -> "failed ${result.exceptionOrNull()}"
                    lyrics == null -> "nothing"
                    else -> "${lyrics.provider}, ${entries.count { it.text.isNotBlank() }} lines, ${lyricsTimingKind(entries)}; first: ${entries.firstOrNull { it.text.isNotBlank() }?.text}"
                },
            )
        }
        val auto = runBlocking {
            SonderLyricsRepository.getLyrics("4NRXx6U8ABQ", "Blinding Lights", "The Weeknd", 200_000L, "After Hours", skipCache = true)
        }
        report.appendLine("AUTO: ${auto?.provider}")
        System.getenv("LYRICS_LIVE_REPORT")?.let { java.io.File(it).writeText(report.toString()) }
        println(report)
        assertTrue("no source answered:\n$report", found > 0 && auto != null)
    }
}

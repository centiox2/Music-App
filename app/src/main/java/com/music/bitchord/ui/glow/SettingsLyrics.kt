/*
 * Lyrics settings, after Metrolist's (https://github.com/metrolistgroup/metrolist, GPL-3.0):
 * the same groups (display, behaviour, accessibility), the same switches, a live preview of
 * the lyrics as they will look, and pages for the sources, translation and romanization.
 */
package com.music.bitchord.ui.glow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.repository.SonderLyricsRepository
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.components.lyrics.LyricsView
import com.music.bitchord.ui.glow.lyrics.MetrolistTheme
import com.music.bitchord.ui.glow.lyrics.TranslationPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ANIMATION_STYLES = listOf(
    "Apple" to "Apple Music",
    "Braccato" to "Braccato",
    "Expressive" to "Expressive",
    "Simple" to "Simple",
    "None" to "None",
)

private val TEXT_POSITIONS = listOf("LEFT" to "Left", "CENTER" to "Centre", "RIGHT" to "Right")

/** A few lines with word timing, so the preview shows the chosen animation without a song. */
private val PREVIEW_LYRICS = """
[00:00.50]<00:00.50>Every <00:00.90>colour <00:01.40>in <00:01.60>the <00:01.80>morning <00:02.60>light<00:03.40>
[00:03.80]<00:03.80>Falls <00:04.20>across <00:04.80>the <00:05.00>window, <00:05.80>soft <00:06.30>and <00:06.60>bright<00:07.40>
[00:07.80]{bg}<00:07.80>(soft <00:08.20>and <00:08.50>bright)<00:09.10>
[00:09.40]<00:09.40>Hold <00:09.80>the <00:10.00>song <00:10.50>a <00:10.70>little <00:11.20>longer<00:12.20>
[00:12.60]<00:12.60>Sing <00:13.00>it <00:13.20>back <00:13.60>to <00:13.80>me<00:15.00>
""".trim()

private const val PREVIEW_LENGTH_MS = 16_000L

/** The chosen look, live: the playing song's lyrics when it has some, a sample otherwise. */
@Composable
private fun LyricsPreviewCard() {
    val g = LocalGlow.current
    val c = Glow.colors
    val state by g.vm.lyricsState.collectAsStateWithLifecycle()
    val playing = g.player.isPlaying && state.entries.isNotEmpty()
    val sample = remember { LyricsUtils.parseLyrics(PREVIEW_LYRICS) }
    val reduceMotion by com.music.bitchord.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    // With Reduce motion on, the sample rests mid-line instead of playing.
    var clock by remember { mutableLongStateOf(5_200L) }
    LaunchedEffect(playing, reduceMotion) {
        if (playing || reduceMotion) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { now -> clock = (now - start) % PREVIEW_LENGTH_MS }
        }
    }
    val player = g.player
    Column(
        Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.glass),
    ) {
        Text(
            if (playing) "Preview · ${player.song?.title.orEmpty()}" else "Preview",
            style = GlowType.label,
            color = c.textSecondary,
            maxLines = 1,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
        )
        Box(Modifier.fillMaxWidth().height(260.dp)) {
            MetrolistTheme {
                LyricsView(
                    noLyricsText = "",
                    autoScrollText = "Back to the song",
                    lyricsProvidedBy = { "Lyrics from $it" },
                    lyrics = if (playing) state.entries else sample,
                    agents = if (playing) state.document?.agents.orEmpty() else emptyMap(),
                    provider = null,
                    positionReader = if (playing) {
                        { g.controller?.currentPosition ?: player.position.positionMs }
                    } else {
                        { clock }
                    },
                    timingOffsetMs = if (playing) state.timingOffsetMs else 0,
                    isPlaying = playing || !reduceMotion,
                    onSeek = { ms, _ -> if (playing) g.controller?.seekTo(ms) },
                    textColor = c.text,
                    songId = if (playing) state.videoId else "preview",
                    textSizeMultiplier = 0.8f,
                    isLiquidBackground = false,
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsSettingsScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    val s = Settings.shared
    val keepOn by GlowPrefs.lyricsKeepScreenOn.collectAsStateWithLifecycle()
    val translate by TranslationPrefs.showTranslation.collectAsStateWithLifecycle()
    val translateProvider by TranslationPrefs.provider.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    SettingsPage("Lyrics") {
        LyricsPreviewCard()

        GroupLabel("Display")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text("Animation", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ANIMATION_STYLES.forEach { (key, label) ->
                        GlowChip(label, s.lyricsAnimationStyle.equals(key, true), pill = true) { s.lyricsAnimationStyle = key }
                    }
                }
            }
            CardDivider()
            SliderSetting("Text size", "${s.lyricsTextSize.roundToInt()}", s.lyricsTextSize, 18f..40f) {
                s.lyricsTextSize = it.roundToInt().toFloat()
            }
            CardDivider()
            SliderSetting("Line spacing", "%.1f×".format(s.lyricsLineSpacing), s.lyricsLineSpacing, 1f..2f) {
                s.lyricsLineSpacing = (it * 10).roundToInt() / 10f
            }
            CardDivider()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text("Alignment", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                Spacer(Modifier.height(8.dp))
                Segmented(TEXT_POSITIONS.map { it.second }, TEXT_POSITIONS.indexOfFirst { it.first == s.lyricsTextPosition }.coerceAtLeast(0)) {
                    s.lyricsTextPosition = TEXT_POSITIONS[it].first
                }
            }
            CardDivider()
            SwitchRow("Duet sides", s.respectAgentPositioning, { s.respectAgentPositioning = it }, subtitle = "A second singer's lines sit on the other side")
            CardDivider()
            SwitchRow("Always show background vocals", s.lyricsAlwaysShowBackgroundLines, { s.lyricsAlwaysShowBackgroundLines = it }, subtitle = "Not only while they're being sung")
            CardDivider()
            SwitchRow("Neutral colour", s.lyricsNeutralColor, { s.lyricsNeutralColor = it }, subtitle = "Plain white or black instead of the cover's tint")
        }

        GroupLabel("Behaviour")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Prefer word-by-word", s.preferWordSyncedLyrics, { s.preferWordSyncedLyrics = it }, subtitle = "Keep looking when a source only has line timing")
            CardDivider()
            SwitchRow("Follow the song", s.lyricsAutoScroll, { s.lyricsAutoScroll = it }, subtitle = "Scroll to the line being sung")
            CardDivider()
            SwitchRow("Tap a line to play it", s.lyricsClickToSeek, { s.lyricsClickToSeek = it })
            CardDivider()
            SwitchRow("Keep screen on", keepOn, GlowPrefs::setLyricsKeepScreenOn, subtitle = "While lyrics are open")
            CardDivider()
            SliderSetting(
                "Timing for every song",
                when {
                    s.globalLyricsOffsetMs == 0 -> "In time"
                    s.globalLyricsOffsetMs > 0 -> "+${s.globalLyricsOffsetMs} ms"
                    else -> "${s.globalLyricsOffsetMs} ms"
                },
                s.globalLyricsOffsetMs.toFloat(),
                -2000f..2000f,
                subtitle = "Moves every song's lyrics earlier or later. One song's own timing is in the lyrics menu.",
            ) { s.globalLyricsOffsetMs = (it / 50).roundToInt() * 50 }
        }

        GroupLabel("Accessibility")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Exact timing", s.lyricsActiveByRealTiming, { s.lyricsActiveByRealTiming = it }, subtitle = "Light a line only while it's sung, not early to read ahead")
            CardDivider()
            SwitchRow("Blur other lines", s.lyricsProgressiveBlur, { s.lyricsProgressiveBlur = it }, subtitle = "Lines away from the one being sung fade into a blur")
            CardDivider()
            SwitchRow("Glowing words", s.lyricsPlusLighter, { s.lyricsPlusLighter = it }, subtitle = "Sung words brighten the colours behind them (moving background)")
        }

        GroupLabel("Sources and language")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            val order = LyricsProvider.parseUserOrderFromStoredCsv(s.lyricsProviderOrder)
                .filter { it != LyricsProvider.LYPRIO || SonderLyricsRepository.lyprioAvailable }
            val enabled = LyricsProvider.parseEnabledFromStoredCsv(s.lyricsEnabledProviders)
            SettingRow(
                "Sources",
                icon = Icons.Rounded.Search,
                subtitle = order.filter { it in enabled }.take(3).joinToString(", ") { it.label() } + if (order.count { it in enabled } > 3) "…" else "",
                chevron = true,
            ) { g.push(Route.SettingsLyricsSources) }
            CardDivider(start = 58.dp)
            SettingRow("Translation", icon = Icons.Rounded.Translate, value = if (translate) translateProvider.label else "Off", chevron = true) { g.push(Route.SettingsTranslation) }
            CardDivider(start = 58.dp)
            SettingRow("Romanization", icon = Icons.Rounded.Language, value = if (s.lyricsRomanizationEnabled) "On" else "Off", chevron = true) { g.push(Route.SettingsLyricsRomanization) }
        }

        GroupLabel("Saved lyrics")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Clear saved lyrics", subtitle = "Lyrics found before are fetched again. Your edits stay.", titleColor = c.danger) { confirmClear = true }
            CardDivider()
            SettingRow("Reset lyrics settings", subtitle = "Back to Metrolist's defaults") {
                s.resetLyrics()
                g.notify("Lyrics settings reset")
            }
        }
        Text(
            "Lyrics, their animations and these settings come from Metrolist.",
            style = GlowType.caption.copy(fontSize = 12.sp),
            color = c.textTertiary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
    if (confirmClear) {
        GlowDialog({ confirmClear = false }) {
            Text("Clear saved lyrics?", style = GlowType.title, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text("Lyrics will be fetched again the next time each song plays. Your edits stay.", style = GlowType.bodyRegular, color = c.textSecondary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            PillButton("Clear", Modifier.fillMaxWidth(), height = 48.dp, danger = true) {
                confirmClear = false
                scope.launch(Dispatchers.IO) {
                    SonderLyricsRepository.clearSaved()
                    com.music.bitchord.data.LyricsCache.clear(g.context)
                }
                g.notify("Saved lyrics cleared")
            }
            Spacer(Modifier.height(8.dp))
            PillButton("Cancel", Modifier.fillMaxWidth(), primary = false, height = 48.dp) { confirmClear = false }
        }
    }
}

/** A labelled slider row: title and value above, the slider below. */
@Composable
internal fun SliderSetting(
    title: String,
    value: String,
    current: Float,
    range: ClosedFloatingPointRange<Float>,
    subtitle: String? = null,
    onChange: (Float) -> Unit,
) {
    val c = Glow.colors
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
            Text(value, style = GlowType.body, color = c.textSecondary)
        }
        if (subtitle != null) Text(subtitle, style = GlowType.secondary, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        GlowSlider(value = current.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

/** How Metrolist names each source. */
internal fun LyricsProvider.label(): String = when (this) {
    LyricsProvider.LYPRIO -> "Lyprio"
    LyricsProvider.BETTERLYRICS -> "BetterLyrics"
    LyricsProvider.LRCRED -> "lrc.red"
    LyricsProvider.UNISON -> "Unison"
    LyricsProvider.LRCLIB -> "LrcLib"
    LyricsProvider.KUGOU -> "KuGou"
    LyricsProvider.PAXSENIX -> "Paxsenix"
    LyricsProvider.SIMPMUSIC -> "SimpMusic"
    LyricsProvider.YOUTUBESUBTITLE -> "YouTube captions"
    LyricsProvider.YOUTUBE -> "YouTube Music"
    LyricsProvider.USER -> "Your lyrics"
    LyricsProvider.AUTO -> "Automatic"
}

private fun LyricsProvider.detail(): String = when (this) {
    LyricsProvider.LYPRIO -> "Metrolist's own service, asking many sources at once"
    LyricsProvider.BETTERLYRICS -> "Apple Music lyrics, word by word"
    LyricsProvider.LRCRED -> "Word by word, matched by recording"
    LyricsProvider.UNISON -> "Community lyrics, word by word"
    LyricsProvider.LRCLIB -> "Open database, line by line"
    LyricsProvider.KUGOU -> "Line by line, strong for Chinese songs"
    LyricsProvider.PAXSENIX -> "Apple Music and Musixmatch, word by word"
    LyricsProvider.SIMPMUSIC -> "Lyrics shared by SimpMusic listeners"
    LyricsProvider.YOUTUBESUBTITLE -> "The video's captions"
    LyricsProvider.YOUTUBE -> "The lyrics tab in YouTube Music"
    else -> ""
}

/**
 * Metrolist's source order: each source on or off, moved with the arrows. The app asks them in
 * this order (Lyprio and its lrc.red / LrcLib fallbacks lead when Lyprio is available), and
 * YouTube's captions and lyrics are asked last.
 */
@Composable
fun LyricsSourcesScreen() {
    val c = Glow.colors
    val s = Settings.shared
    val order = LyricsProvider.parseUserOrderFromStoredCsv(s.lyricsProviderOrder)
        .filter { it != LyricsProvider.LYPRIO || SonderLyricsRepository.lyprioAvailable }
    val enabled = LyricsProvider.parseEnabledFromStoredCsv(s.lyricsEnabledProviders)
    fun save(newOrder: List<LyricsProvider>) {
        val hidden = LyricsProvider.parseUserOrderFromStoredCsv(s.lyricsProviderOrder).filterNot { it in newOrder }
        s.lyricsProviderOrder = (newOrder + hidden).joinToString(",") { it.name }
    }
    SettingsPage("Lyrics sources") {
        Text(
            "Sources are asked from the top down. A source lower down is used when the ones above it have nothing, or when it has word-by-word timing and you prefer that.",
            style = GlowType.bodyRegular.copy(fontSize = 15.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            order.forEachIndexed { i, provider ->
                Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = GlowType.body.copy(fontWeight = FontWeight.SemiBold), color = c.textSecondary, modifier = Modifier.width(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text(provider.label(), style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                        Text(provider.detail(), style = GlowType.secondary, color = c.textSecondary, maxLines = 2)
                    }
                    GlowSwitch(provider in enabled, { on ->
                        val next = if (on) enabled + provider else enabled - provider
                        s.lyricsEnabledProviders = if (next.isEmpty()) "NONE" else next.joinToString(",") { it.name }
                    })
                    Column {
                        IconTap(Icons.Rounded.ArrowUpward, "Move up", size = 30.dp, iconSize = 18.dp, enabled = i > 0) {
                            save(order.toMutableList().apply { add(i - 1, removeAt(i)) })
                        }
                        IconTap(Icons.Rounded.ArrowDownward, "Move down", size = 30.dp, iconSize = 18.dp, enabled = i < order.lastIndex) {
                            save(order.toMutableList().apply { add(i + 1, removeAt(i)) })
                        }
                    }
                }
                if (i < order.lastIndex) CardDivider()
            }
        }
        GroupLabel("Always asked last")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("YouTube captions", s.lyricsYoutubeCaptionsEnabled, { s.lyricsYoutubeCaptionsEnabled = it }, subtitle = "The video's own captions, when nothing else has the song")
            CardDivider()
            SettingRow("YouTube Music", subtitle = "The lyrics tab in YouTube Music, always the last resort")
        }
        GlassCard(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            SwitchRow("Prefer word-by-word", s.preferWordSyncedLyrics, { s.preferWordSyncedLyrics = it }, subtitle = "Keep looking when a source only has line timing")
        }
        if (!SonderLyricsRepository.lyprioAvailable) {
            Text(
                "Lyprio, Metrolist's own lyrics service, needs a key built into the app, so this build asks the other sources directly.",
                style = GlowType.secondary,
                color = c.textTertiary,
                modifier = Modifier.padding(horizontal = 22.dp),
            )
        }
    }
}

private val ROMANIZE_LANGUAGES = listOf(
    "Japanese", "Korean", "Chinese", "Arabic", "Hindi", "Punjabi", "Thai",
    "Russian", "Ukrainian", "Serbian", "Bulgarian", "Belarusian", "Kyrgyz", "Macedonian",
)

/** Metrolist's romanization: lyrics in other scripts written out in Latin letters. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsRomanizationScreen() {
    val c = Glow.colors
    val s = Settings.shared
    val chosen = s.lyricsRomanizeLanguages.split(',').mapNotNull { part ->
        val p = part.split(':', limit = 2)
        p.getOrNull(0)?.takeIf { p.getOrNull(1)?.toBooleanStrictOrNull() ?: false }
    }.toSet()
    SettingsPage("Romanization") {
        Text(
            "Shows lyrics written in other scripts in Latin letters, under each line or in its place. Dictionaries for Japanese and Chinese are downloaded the first time they're needed.",
            style = GlowType.bodyRegular.copy(fontSize = 15.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Romanize lyrics", s.lyricsRomanizationEnabled, { s.lyricsRomanizationEnabled = it }, icon = Icons.Rounded.Language)
            CardDivider(start = 58.dp)
            SwitchRow("Romanization as the main line", s.lyricsRomanizeAsMain, { s.lyricsRomanizeAsMain = it }, icon = Icons.Rounded.FormatAlignCenter, subtitle = "The original script moves underneath")
            if (s.lyricsRomanizeAsMain) {
                CardDivider(start = 58.dp)
                SwitchRow("Show the original too", s.lyricsShowOriginalLyrics, { s.lyricsShowOriginalLyrics = it })
            }
            CardDivider(start = 58.dp)
            SwitchRow("Word by word", s.lyricsSyllableRomanizationEnabled, { s.lyricsSyllableRomanizationEnabled = it }, subtitle = "Romanized words light up with the sung ones")
            CardDivider(start = 58.dp)
            SwitchRow("Cyrillic line by line", s.lyricsRomanizeCyrillicByLine, { s.lyricsRomanizeCyrillicByLine = it }, subtitle = "Decide the language per line, for songs that mix them")
        }
        GroupLabel("Languages")
        FlowRow(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ROMANIZE_LANGUAGES.forEach { language ->
                GlowChip(language, language in chosen, pill = true) {
                    val next = if (language in chosen) chosen - language else chosen + language
                    s.lyricsRomanizeLanguages = ROMANIZE_LANGUAGES.joinToString(",") { "$it:${it in next}" }
                }
            }
        }
    }
}

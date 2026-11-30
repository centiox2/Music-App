package com.sonder.ui.glow

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.metrolist.android.BuildConfig
import com.sonder.backend.lyrics.LyricsSource
import com.sonder.backend.settings.AppSettings
import com.sonder.backend.settings.ThemeMode
import com.sonder.backend.download.Downloads
import com.metrolist.shared.ui.settings.SettingsPageId
import com.sonder.ui.glow.lyrics.TranslationPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A pushed settings page: back + title, scrolling content, no tab bar. */
@Composable
internal fun SettingsPage(
    title: String,
    large: Boolean = false,
    glow: Boolean = false,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = LocalGlow.current
    GlowScreen(glowUrl = g.player.song?.thumbnailUrl, showGlow = glow) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            TopBar(onBack = { g.pop() }, title = if (large) null else title, actions = actions)
            if (large) {
                Text(title, style = GlowType.display.copy(fontSize = 34.sp), color = Glow.colors.text, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            }
            content()
            Spacer(Modifier.height(40.dp))
        }
    }
}

private data class SettingEntry(val key: String, val section: String, val row: @Composable () -> Unit)

/**
 * Settings: Cover Glow's own look and feel first, then every page of
 * Metrolist's settings, which [MetroSettingsScreen] draws in the same style.
 */
@Composable
fun SettingsScreen() {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val account by vm.account.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val fromArtwork by GlowPrefs.glowFromArtwork.collectAsStateWithLifecycle()
    val pureBlack by GlowPrefs.pureBlack.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lowMemory by AppSettings.lowMemoryMode.collectAsStateWithLifecycle()
    val startTab by GlowPrefs.startTab.collectAsStateWithLifecycle()
    val synced by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val translate by TranslationPrefs.showTranslation.collectAsStateWithLifecycle()
    val translateProvider by TranslationPrefs.provider.collectAsStateWithLifecycle()
    val registry = rememberMetroSettingsRegistry()
    var query by remember { mutableStateOf("") }
    var accountMenu by remember { mutableStateOf(false) }

    val entries = buildList {
        add(
            SettingEntry("Theme colour", "Cover Glow") {
                SettingRow("Theme colour", icon = Icons.Rounded.Palette, subtitle = "Tints the app with the playing cover", value = if (fromArtwork) "From album art" else "Fixed", chevron = true) { g.push(Route.SettingsTheme) }
            },
        )
        add(
            SettingEntry("Dark mode", "Cover Glow") {
                SettingRow(
                    "Dark mode",
                    icon = Icons.Rounded.DarkMode,
                    value = when (theme) {
                        ThemeMode.DARK -> "Always"
                        ThemeMode.LIGHT -> "Never"
                        ThemeMode.SYSTEM -> "System"
                    },
                    chevron = true,
                ) { g.push(Route.SettingsTheme) }
            },
        )
        add(
            SettingEntry("Pure black", "Cover Glow") {
                SwitchRow("Pure black", pureBlack, GlowPrefs::setPureBlack, icon = Icons.Rounded.Contrast, subtitle = "Saves battery on OLED screens")
            },
        )
        add(
            SettingEntry("Reduce motion", "Cover Glow") {
                SwitchRow("Reduce motion", reduceMotion, AppSettings::setReduceAnimation, icon = Icons.Rounded.Animation)
            },
        )
        add(
            SettingEntry("Performance", "Cover Glow") {
                SettingRow(
                    "Performance",
                    icon = Icons.Rounded.Memory,
                    subtitle = "Effects, lyrics animation and memory, one switch each. For slow TVs",
                    value = if (lowMemory) "Low-memory" else null,
                    chevron = true,
                ) { g.push(Route.SettingsPerformance) }
            },
        )
        add(
            SettingEntry("Start on", "Cover Glow") {
                SettingRow("Start on", icon = Icons.Rounded.Home, value = listOf("Home", "Search", "Library")[startTab], chevron = true) {
                    GlowPrefs.setStartTab((startTab + 1) % 3)
                }
            },
        )
        add(
            SettingEntry("Lyrics sources", "Lyrics") {
                SettingRow("Lyrics sources", icon = Icons.Rounded.Lyrics, subtitle = "Order, timing and text size", chevron = true) { g.push(Route.SettingsLyrics) }
            },
        )
        add(
            SettingEntry("Synced lyrics", "Lyrics") {
                SwitchRow("Synced lyrics", synced, AppSettings::setSyncedLyrics, icon = Icons.Rounded.Lyrics, subtitle = "Follow along line by line")
            },
        )
        add(
            SettingEntry("Lyrics translation", "Lyrics") {
                SettingRow("Translation", icon = Icons.Rounded.Translate, value = if (translate) translateProvider.label else "Off", chevron = true) { g.push(Route.SettingsTranslation) }
            },
        )
        registry.rootGroups.forEach { group ->
            group.pages.mapNotNull { registry[it] }.filter { it.id in MetroSettingsShown }.forEach { page ->
                val terms = (listOf(page.title) + page.searchTerms + page.groups.flatMap { grp -> grp.items.map { it.title } }).joinToString(" ")
                add(
                    SettingEntry(terms, group.title) {
                        SettingRow(page.title, icon = page.icon, subtitle = page.subtitle, chevron = true) { g.push(Route.MetroSettings(page.id)) }
                    },
                )
            }
        }
        add(
            SettingEntry("Integrations Last.fm ListenBrainz Discord scrobbling", "Connections") {
                SettingRow("Integrations", icon = Icons.Rounded.Link, subtitle = "Last.fm, ListenBrainz and Discord", chevron = true) { g.push(Route.SettingsLastFm) }
            },
        )
        add(
            SettingEntry("Listen together", "Connections") {
                SettingRow("Listen together", icon = Icons.Rounded.Groups, subtitle = "Server, approvals and blocked listeners", chevron = true) { g.push(Route.ListenTogetherSettings) }
            },
        )
        add(
            SettingEntry("Logs", "About") {
                SettingRow("Logs", icon = Icons.Rounded.BugReport, subtitle = "What the app has been doing, and any crashes", chevron = true) { g.push(Route.SettingsLogs) }
            },
        )
        add(
            SettingEntry("About", "About") {
                SettingRow("About", icon = Icons.Rounded.Info, value = BuildConfig.VERSION_NAME, chevron = true) { g.push(Route.MetroSettings(SettingsPageId.ABOUT)) }
            },
        )
    }
    val shown = if (query.isBlank()) entries else entries.filter { it.key.contains(query, true) || it.section.contains(query, true) }

    SettingsPage("Settings", large = true, glow = true) {
        SearchField(query, { query = it }, "Search settings", Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), height = 42.dp)
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(c.glass)
                .clickable { if (signedIn) accountMenu = true else g.signInOpen = true }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InitialAvatar(account?.name ?: "?", size = 50.dp, imageUrl = account?.thumbnailUrl, background = c.accent, textColor = Color(0xFF111111))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GlowText(if (signedIn) account?.name ?: "Your account" else "Sign in", GlowType.titleSmall, maxLines = 1)
                GlowText(
                    if (signedIn) account?.email?.ifBlank { null } ?: "Signed in with YouTube Music" else "Sync your library, playlists and likes",
                    GlowType.secondary,
                    color = c.textSecondary,
                    maxLines = 1,
                )
            }
            ChevronRight()
        }
        shown.groupBy { it.section }.forEach { (section, rows) ->
            GroupLabel(section)
            GlassCard(Modifier.padding(horizontal = 20.dp)) {
                rows.forEachIndexed { i, entry ->
                    entry.row()
                    if (i < rows.lastIndex) CardDivider(start = 58.dp)
                }
            }
        }
        if (query.isBlank()) {
            Text(
                "Sonder is the Cover Glow interface on Metrolist (GPL-3.0). Not affiliated with YouTube or Google.",
                style = GlowType.caption.copy(fontSize = 12.sp),
                color = c.textTertiary,
                modifier = Modifier.padding(20.dp).clickable {
                    runCatching {
                        g.context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/MetrolistGroup/Metrolist")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
            )
        }
    }

    if (accountMenu) {
        GlowSheet({ accountMenu = false }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialAvatar(account?.name ?: "?", size = 48.dp, imageUrl = account?.thumbnailUrl, background = c.accent, textColor = Color(0xFF111111))
                Spacer(Modifier.width(14.dp))
                Column {
                    GlowText(account?.name ?: "Your account", GlowType.titleSmall)
                    GlowText(account?.email.orEmpty(), GlowType.secondary, color = c.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            MenuRow(Icons.Rounded.SwitchAccount, "Switch channel") {
                accountMenu = false
                g.channelPickerAfterSignIn = false
                g.channelPickerOpen = true
            }
            MenuRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", danger = true) {
                accountMenu = false
                vm.signOut()
            }
        }
    }
}

// ---- Theme ----

@Composable
fun ThemeScreen() {
    val c = Glow.colors
    val g = LocalGlow.current
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val fromArtwork by GlowPrefs.glowFromArtwork.collectAsStateWithLifecycle()
    val fixed by GlowPrefs.fixedColor.collectAsStateWithLifecycle()
    val pureBlack by GlowPrefs.pureBlack.collectAsStateWithLifecycle()
    SettingsPage("Theme") {
        // Live preview: a small phone wearing the current glow.
        Box(
            Modifier
                .padding(vertical = 10.dp)
                .align(Alignment.CenterHorizontally)
                .size(width = 156.dp, height = 266.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(c.base)
                .border(3.dp, c.glassStrong, RoundedCornerShape(24.dp)),
        ) {
            CoverGlow(g.player.song?.thumbnailUrl, height = 266.dp, intensity = 0.9f)
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(18.dp))
                Cover(g.player.song?.thumbnailUrl, size = 122.dp, shape = RoundedCornerShape(8.dp))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth(0.66f).height(8.dp).clip(CircleShape).background(c.text).align(Alignment.Start))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.4f).height(6.dp).clip(CircleShape).background(c.textSecondary).align(Alignment.Start))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(c.textTertiary))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.size(32.dp).clip(CircleShape).background(c.primary))
            }
        }
        GroupLabel("Colour")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("From album art", subtitle = "Changes with every song", onClick = { GlowPrefs.setGlowFromArtwork(true) }, trailing = { GlowRadio(fromArtwork) })
            CardDivider()
            SettingRow("Fixed colour", onClick = { GlowPrefs.setGlowFromArtwork(false) }, trailing = { GlowRadio(!fromArtwork) })
            Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlowPrefs.fixedPalette.forEach { color ->
                    val chosen = !fromArtwork && fixed == color
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(color))
                            .border(if (chosen) 3.dp else 1.5.dp, if (chosen) c.text else Color(color).copy(alpha = 0.6f), CircleShape)
                            .clickable {
                                GlowPrefs.setFixedColor(color)
                                GlowPrefs.setGlowFromArtwork(false)
                            },
                    )
                }
            }
        }
        GroupLabel("Glow strength")
        val intensity by GlowPrefs.glowIntensity.collectAsStateWithLifecycle()
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Subtle", style = GlowType.secondary, color = c.textSecondary)
            GlowSlider(
                value = intensity,
                onValueChange = { GlowPrefs.setGlowIntensity((it * 10).roundToInt() / 10f) },
                valueRange = 0.3f..1.5f,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            Text("Vivid", style = GlowType.secondary, color = c.textSecondary)
        }
        GroupLabel("Player")
        val liquid by GlowPrefs.liquidBackground.collectAsStateWithLifecycle()
        val shadow by GlowPrefs.coverShadow.collectAsStateWithLifecycle()
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Liquid background", liquid, GlowPrefs::setLiquidBackground, subtitle = "The cover's colours flow slowly behind the player")
            CardDivider()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cover shadow", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
                    Text(if (shadow < 0.05f) "Off" else "${(shadow * 100).roundToInt()}%", style = GlowType.body, color = c.textSecondary)
                }
                GlowSlider(value = shadow, onValueChange = { GlowPrefs.setCoverShadow((it * 20).roundToInt() / 20f) })
            }
        }
        GroupLabel("Mode")
        Segmented(listOf("System", "Dark", "Light"), when (theme) { ThemeMode.SYSTEM -> 0; ThemeMode.DARK -> 1; ThemeMode.LIGHT -> 2 }, Modifier.padding(horizontal = 20.dp)) {
            AppSettings.setThemeMode(listOf(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT)[it])
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.padding(horizontal = 6.dp)) {
            SwitchRow("Pure black", pureBlack, GlowPrefs::setPureBlack, subtitle = "Saves battery on OLED screens")
        }
    }
}

// ---- Lyrics sources ----

/**
 * Moves the source shown at [from] to [to] among the [shown] ones. The stored order also holds
 * sources this list doesn't show; moving within that list used to swap with a hidden one, so a
 * tap on an arrow could change nothing that could be seen.
 */
internal fun moveSource(shown: List<LyricsSource>, order: List<LyricsSource>, from: Int, to: Int): List<LyricsSource> {
    if (from !in shown.indices || to !in shown.indices) return order
    val moved = shown.toMutableList().apply { add(to, removeAt(from)) }
    return moved + order.filterNot { it in moved }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsSourcesScreen() {
    val c = Glow.colors
    val order by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val enabled by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val syllable by AppSettings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    val synced by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val offset by AppSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val sources = order.filter { it in LyricsSource.offered }
    SettingsPage("Lyrics sources") {
        Text(
            "The app tries each source from top to bottom and uses the first one that has lyrics. Use the arrows to change the order.",
            style = GlowType.bodyRegular.copy(fontSize = 16.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            sources.forEachIndexed { i, source ->
                Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = GlowType.body.copy(fontWeight = FontWeight.SemiBold), color = c.textSecondary, modifier = Modifier.width(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text(source.label, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                        Text(if (source.wordSynced) "Synced · word-by-word" else source.detail, style = GlowType.secondary, color = c.textSecondary, maxLines = 2)
                    }
                    GlowSwitch(source in enabled, { on ->
                        AppSettings.setLyricsSources(if (on) enabled + source else enabled - source)
                    })
                    Column {
                        IconTap(Icons.Rounded.ArrowUpward, "Move up", size = 30.dp, iconSize = 18.dp, enabled = i > 0) {
                            AppSettings.setLyricsSourceOrder(moveSource(sources, order, i, i - 1))
                        }
                        IconTap(Icons.Rounded.ArrowDownward, "Move down", size = 30.dp, iconSize = 18.dp, enabled = i < sources.lastIndex) {
                            AppSettings.setLyricsSourceOrder(moveSource(sources, order, i, i + 1))
                        }
                    }
                }
                if (i < sources.lastIndex) CardDivider()
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.padding(horizontal = 6.dp)) {
            Column {
                SwitchRow("Synced lyrics", synced, AppSettings::setSyncedLyrics, subtitle = "Follow along line by line")
                SwitchRow("Prefer word-by-word", syllable, AppSettings::setPrioritizeSyllableSync, subtitle = "Use karaoke timing when a source has it")
            }
        }
        GroupLabel("Timing offset")
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            GlowSlider(
                value = offset.toFloat(),
                onValueChange = { AppSettings.setLyricsOffsetMs((it / 100).roundToInt() * 100) },
                valueRange = AppSettings.MIN_LYRICS_OFFSET_MS.toFloat()..AppSettings.MAX_LYRICS_OFFSET_MS.toFloat(),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text("%+.1f s".format(offset / 1000f), style = GlowType.body, color = c.text, modifier = Modifier.width(60.dp))
        }
        LyricsDisplaySection()
    }
}


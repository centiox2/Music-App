/*
 * The settings home: the account, then one row per area, each opening a page that holds
 * everything about it. Search looks through every setting on every page and opens the page
 * a result lives on.
 */
package com.music.bitchord.ui.glow

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode

/** A settings area on the home page. */
private data class SettingsArea(
    val title: String,
    val icon: ImageVector,
    val tint: Color,
    val route: Route,
)

/** One setting, for search: where it lives and what else it might be called. */
private data class SettingsTopic(
    val title: String,
    val area: SettingsArea,
    val section: String,
    val keywords: String = "",
) {
    fun matches(query: String): Boolean =
        title.contains(query, true) || section.contains(query, true) || keywords.contains(query, true) || area.title.contains(query, true)
}

private val Appearance = SettingsArea("Appearance", Icons.Rounded.Palette, Color(0xFFE0569B), Route.SettingsTheme)
private val Playback = SettingsArea("Playback & audio", Icons.Rounded.PlayCircle, Color(0xFFF27A3A), Route.SettingsPlaybackOptions)
private val Lyrics = SettingsArea("Lyrics", Icons.Rounded.Lyrics, Color(0xFF8C6CF2), Route.SettingsLyrics)
private val LockScreen = SettingsArea("Lock screen", Icons.Rounded.Lock, Color(0xFF5B6CF0), Route.SettingsLockScreen)
private val Library = SettingsArea("Library & downloads", Icons.Rounded.CloudDownload, Color(0xFF2FA7D9), Route.SettingsStorage)
private val Scrobbling = SettingsArea("Scrobbling", Icons.Rounded.Podcasts, Color(0xFFD9443C), Route.SettingsLastFm)
private val Privacy = SettingsArea("Privacy & backup", Icons.Rounded.Shield, Color(0xFF3FAF6C), Route.SettingsPrivacy)
private val Performance = SettingsArea("Performance", Icons.Rounded.Memory, Color(0xFF6E7C8C), Route.SettingsPerformance)
private val Logs = SettingsArea("Logs", Icons.Rounded.BugReport, Color(0xFF6E7C8C), Route.SettingsLogs)

/** Every setting the search can find, by the page it's on. */
private val TOPICS: List<SettingsTopic> = listOf(
    SettingsTopic("Dark mode", Appearance, "Mode", "theme light system night"),
    SettingsTopic("Pure black", Appearance, "Mode", "oled amoled battery"),
    SettingsTopic("Colour from album art", Appearance, "Colour", "theme tint accent fixed color"),
    SettingsTopic("Glow strength", Appearance, "Glow", "intensity vivid subtle"),
    SettingsTopic("Liquid background", Appearance, "Player", "moving animated background"),
    SettingsTopic("Cover shadow", Appearance, "Player", "artwork"),
    SettingsTopic("Open on", Appearance, "Layout and motion", "start tab home search library"),
    SettingsTopic("Reduce motion", Appearance, "Layout and motion", "animations"),
    SettingsTopic("Audio quality", Playback, "Streaming", "bitrate wifi mobile data lossless"),
    SettingsTopic("Equalizer", Playback, "Sound", "eq bass treble preset"),
    SettingsTopic("Autoplay", Playback, "Queue", "radio similar songs"),
    SettingsTopic("Don't repeat suggestions", Playback, "Queue"),
    SettingsTopic("Prefer songs over videos", Playback, "Queue", "music video audio"),
    SettingsTopic("Match versions", Playback, "Queue"),
    SettingsTopic("Stop when the app is closed", Playback, "Queue", "swipe away"),
    SettingsTopic("Automix", Playback, "Transitions", "crossfade dj blend"),
    SettingsTopic("Mix album tracks", Playback, "Transitions", "automix gapless album"),
    SettingsTopic("Normalize volume", Playback, "Sound", "loudness"),
    SettingsTopic("Dolby Atmos", Playback, "Sound"),
    SettingsTopic("Spatial audio", Playback, "Sound", "headphones"),
    SettingsTopic("Prefer USB DAC", Playback, "Sound", "usb output bit perfect"),
    SettingsTopic("Output format", Playback, "Sound", "pcm float"),
    SettingsTopic("Swipe mini player to skip", Playback, "Player", "gesture"),
    SettingsTopic("Hide status bar in player", Playback, "Player"),
    SettingsTopic("Haptic feedback", Playback, "Player", "vibration"),
    SettingsTopic("Lyrics animation", Lyrics, "Display", "apple braccato expressive simple karaoke style"),
    SettingsTopic("Lyrics text size", Lyrics, "Display", "font"),
    SettingsTopic("Line spacing", Lyrics, "Display"),
    SettingsTopic("Lyrics alignment", Lyrics, "Display", "left centre right center"),
    SettingsTopic("Duet sides", Lyrics, "Display", "agent singer"),
    SettingsTopic("Background vocals", Lyrics, "Display"),
    SettingsTopic("Prefer word-by-word", Lyrics, "Behaviour", "synced karaoke syllable"),
    SettingsTopic("Follow the song", Lyrics, "Behaviour", "auto scroll"),
    SettingsTopic("Tap a line to play it", Lyrics, "Behaviour", "seek"),
    SettingsTopic("Keep screen on", Lyrics, "Behaviour"),
    SettingsTopic("Lyrics timing", Lyrics, "Behaviour", "offset delay early late sync"),
    SettingsTopic("Blur other lines", Lyrics, "Accessibility"),
    SettingsTopic("Lyrics sources", Lyrics, "Sources", "provider lrclib betterlyrics kugou paxsenix unison lrc.red"),
    SettingsTopic("Lyrics translation", Lyrics, "Translation", "translate ai deepl openrouter google language"),
    SettingsTopic("Romanization", Lyrics, "Romanization", "japanese korean chinese latin"),
    SettingsTopic("Clear saved lyrics", Lyrics, "Saved lyrics"),
    SettingsTopic("Lock screen player", LockScreen, "Lock screen", "keyguard locked screen off overlay"),
    SettingsTopic("Show while paused", LockScreen, "Lock screen"),
    SettingsTopic("Large clock", LockScreen, "Lock screen", "time"),
    SettingsTopic("Large artwork", LockScreen, "Lock screen", "cover"),
    SettingsTopic("Torch and Sonder buttons", LockScreen, "Lock screen", "flashlight quick actions"),
    SettingsTopic("Keep screen awake", LockScreen, "Lock screen", "timeout battery"),
    SettingsTopic("Sync now", Library, "Your library", "account playlists likes"),
    SettingsTopic("Sync automatically", Library, "Your library"),
    SettingsTopic("Manage downloads", Library, "Downloads", "offline"),
    SettingsTopic("Download on Wi-Fi only", Library, "Downloads", "mobile data"),
    SettingsTopic("Download songs you like", Library, "Downloads", "liked offline"),
    SettingsTopic("Download quality", Library, "Downloads"),
    SettingsTopic("Song cache", Library, "Storage", "space clear"),
    SettingsTopic("Image cache", Library, "Storage", "space clear covers"),
    SettingsTopic("Last.fm", Scrobbling, "Last.fm", "scrobble"),
    SettingsTopic("ListenBrainz", Scrobbling, "ListenBrainz", "scrobble"),
    SettingsTopic("Listening history", Privacy, "History", "pause clear"),
    SettingsTopic("Search history", Privacy, "History", "pause clear"),
    SettingsTopic("Listening statistics", Privacy, "Statistics", "replay stats"),
    SettingsTopic("Backup & restore", Privacy, "Backup", "export import vivi"),
    SettingsTopic("Low-memory mode", Performance, "Memory", "tv slow ram"),
    SettingsTopic("Word-by-word lyrics", Performance, "Lyrics", "slow"),
    SettingsTopic("Diagnostic log", Performance, "Memory"),
)

/** A coloured tile with a white glyph, as on the settings home. */
@Composable
private fun AreaIcon(icon: ImageVector, tint: Color, size: Int = 32) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.28f).dp)).background(tint),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size((size * 0.58f).dp)) }
}

@Composable
private fun AreaRow(area: SettingsArea, summary: String?, onClick: () -> Unit) {
    val c = Glow.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AreaIcon(area.icon, area.tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(area.title, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
            if (!summary.isNullOrBlank()) Text(summary, style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
        }
        ChevronRight()
    }
}

@Composable
private fun AreaCard(rows: List<Pair<SettingsArea, String?>>) {
    val g = LocalGlow.current
    GlassCard(Modifier.padding(horizontal = 20.dp)) {
        rows.forEachIndexed { i, (area, summary) ->
            AreaRow(area, summary) { g.push(area.route) }
            if (i < rows.lastIndex) CardDivider(start = 60.dp)
        }
    }
}

@Composable
fun SettingsScreen() {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val account by vm.account.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val fromArtwork by GlowPrefs.glowFromArtwork.collectAsStateWithLifecycle()
    val wifiQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val smartFade by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val lastfmUser by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val lastfmKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val listenBrainz by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val wifiOnly by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val lowMemory by AppSettings.lowMemoryMode.collectAsStateWithLifecycle()
    val lockScreenOn by AppSettings.lockScreenPlayer.collectAsStateWithLifecycle()
    val pauseListen by GlowPrefs.pauseListenHistory.collectAsStateWithLifecycle()
    val lyricsStyle = com.metrolist.shared.settings.Settings.shared.lyricsAnimationStyle
    var query by remember { mutableStateOf("") }
    var accountMenu by remember { mutableStateOf(false) }

    SettingsPage("Settings", large = true, glow = true) {
        SearchField(query, { query = it }, "Search settings", Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), height = 42.dp)
        Spacer(Modifier.height(10.dp))
        if (query.isNotBlank()) {
            val found = TOPICS.filter { it.matches(query.trim()) }
            if (found.isEmpty()) {
                Text(
                    "No settings match “${query.trim()}”.",
                    style = GlowType.bodyRegular,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                )
            } else {
                GlassCard(Modifier.padding(horizontal = 20.dp)) {
                    found.forEachIndexed { i, topic ->
                        Row(
                            Modifier.fillMaxWidth().clickable { g.push(topic.area.route) }.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AreaIcon(topic.area.icon, topic.area.tint, size = 28)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(topic.title, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                                Text("${topic.area.title} › ${topic.section}", style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
                            }
                            ChevronRight()
                        }
                        if (i < found.lastIndex) CardDivider(start = 56.dp)
                    }
                }
            }
            return@SettingsPage
        }

        // The account
        Row(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(c.glass)
                .clickable { if (signedIn) accountMenu = true else g.signInOpen = true }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InitialAvatar(account?.name ?: "?", size = 52.dp, imageUrl = account?.thumbnailUrl, background = c.accent, textColor = Color(0xFF111111))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GlowText(if (signedIn) account?.name ?: "Your account" else "Sign in", GlowType.titleSmall, maxLines = 1)
                GlowText(
                    if (signedIn) account?.email?.ifBlank { null } ?: "YouTube Music account" else "Sync your library, playlists and likes",
                    GlowType.secondary,
                    color = c.textSecondary,
                    maxLines = 1,
                )
            }
            ChevronRight()
        }

        Spacer(Modifier.height(18.dp))
        AreaCard(
            listOf(
                Appearance to listOf(
                    when (theme) { ThemeMode.DARK -> "Dark"; ThemeMode.LIGHT -> "Light"; ThemeMode.SYSTEM -> "System" },
                    if (fromArtwork) "colour from album art" else "fixed colour",
                ).joinToString(" · "),
                Playback to listOfNotNull(wifiQuality.label, if (smartFade) "Automix" else null, if (autoplay) "Autoplay" else null).joinToString(" · "),
                Lyrics to "${ANIMATION_LABELS[lyricsStyle] ?: lyricsStyle} animation · sources, translation",
                LockScreen to (if (lockScreenOn) "On" else "Off"),
            ),
        )
        Spacer(Modifier.height(14.dp))
        AreaCard(
            listOf(
                Library to (if (wifiOnly) "Downloads on Wi-Fi only" else "Sync, downloads and storage"),
                Scrobbling to listOfNotNull(
                    if (lastfmKey.isNotBlank()) "Last.fm: $lastfmUser" else null,
                    if (listenBrainz) "ListenBrainz" else null,
                ).joinToString(" · ").ifBlank { "Last.fm and ListenBrainz" },
                Privacy to (if (pauseListen) "History paused" else "History, statistics, backup"),
            ),
        )
        Spacer(Modifier.height(14.dp))
        AreaCard(
            listOf(
                Performance to (if (lowMemory) "Low-memory mode" else "Effects and memory"),
                Logs to "What the app has been doing, and any crashes",
            ),
        )
        Spacer(Modifier.height(14.dp))
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                AreaIcon(Icons.Rounded.Info, Color(0xFF6E7C8C))
                Spacer(Modifier.width(14.dp))
                Text("Version", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
                Text(BuildConfig.VERSION_NAME, style = GlowType.secondary.copy(fontSize = 14.sp), color = c.textSecondary)
            }
        }
        Text(
            "Sonder is built on BitChord, with lyrics from Metrolist and parts from ViVi Music (all GPL-3.0). Not affiliated with YouTube or Google.",
            style = GlowType.caption.copy(fontSize = 12.sp),
            color = c.textTertiary,
            modifier = Modifier.padding(20.dp).clickable {
                runCatching {
                    g.context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/kushagrasinghx/BitChord")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
        )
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
            MenuRow(Icons.Rounded.Refresh, "Add another account") {
                accountMenu = false
                g.signInOpen = true
            }
            MenuRow(Icons.AutoMirrored.Rounded.Logout, "Sign out", danger = true) {
                accountMenu = false
                vm.signOut()
            }
        }
    }
}

private val ANIMATION_LABELS = mapOf(
    "Apple" to "Apple Music",
    "Braccato" to "Braccato",
    "Expressive" to "Expressive",
    "Simple" to "Simple",
    "None" to "No",
)

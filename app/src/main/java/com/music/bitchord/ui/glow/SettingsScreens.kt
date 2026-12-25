@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.music.bitchord.ui.glow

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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.scrobbling.LastFM
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.DownloadQuality
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.ui.MainViewModel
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

internal fun EqualizerPreset.label(): String = when (this) {
    EqualizerPreset.FLAT -> "Flat"
    EqualizerPreset.CUSTOM -> "Custom"
    else -> name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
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
    val startTab by GlowPrefs.startTab.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lowMemory by AppSettings.lowMemoryMode.collectAsStateWithLifecycle()
    SettingsPage("Appearance") {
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
        GroupLabel("Mode")
        Segmented(listOf("System", "Dark", "Light"), when (theme) { ThemeMode.SYSTEM -> 0; ThemeMode.DARK -> 1; ThemeMode.LIGHT -> 2 }, Modifier.padding(horizontal = 20.dp)) {
            AppSettings.setThemeMode(listOf(ThemeMode.SYSTEM, ThemeMode.DARK, ThemeMode.LIGHT)[it])
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.padding(horizontal = 6.dp)) {
            SwitchRow("Pure black", pureBlack, GlowPrefs::setPureBlack, subtitle = "Saves battery on OLED screens")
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

        GroupLabel("Layout and motion")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Text("Open on", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                Spacer(Modifier.height(8.dp))
                Segmented(listOf("Home", "Search", "Library"), startTab) { GlowPrefs.setStartTab(it) }
            }
            CardDivider()
            SwitchRow("Reduce motion", reduceMotion, AppSettings::setReduceAnimation, subtitle = "Fewer animations across the app")
            CardDivider()
            SettingRow(
                "Performance",
                subtitle = "Effects and memory, one switch each. For slow phones and TVs",
                value = if (lowMemory) "Low-memory" else null,
                chevron = true,
            ) { g.push(Route.SettingsPerformance) }
        }
    }
}

// ---- Storage ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val limit by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val sizes by produceState(Triple(0L, 0L, 0L), refresh, saved) {
        value = withContext(Dispatchers.IO) {
            val songCache = runCatching { AudioCache.cachedSongs().sumOf { it.bytes } }.getOrDefault(0L)
            val images = context.cacheDir.resolve("image_cache").walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val downloads = saved.values.sumOf { uri ->
                runCatching {
                    val parsed = Uri.parse(uri)
                    if (parsed.scheme == "file" || parsed.scheme == null) java.io.File(parsed.path ?: uri).length()
                    else context.contentResolver.openFileDescriptor(parsed, "r")?.use { it.statSize } ?: 0L
                }.getOrDefault(0L)
            }
            Triple(downloads, songCache, images)
        }
    }
    val (downloads, songCache, images) = sizes
    val total = (downloads + songCache + images).coerceAtLeast(1L)
    var confirm by remember { mutableStateOf<String?>(null) }

    val signedIn by g.vm.signedIn.collectAsStateWithLifecycle()
    val lastSync by GlowPrefs.lastSync.collectAsStateWithLifecycle()
    val autoSync by GlowPrefs.autoSync.collectAsStateWithLifecycle()
    val wifiOnly by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    SettingsPage("Library & downloads") {
        GroupLabel("Your library")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow(
                "Sync now",
                icon = Icons.Rounded.Refresh,
                subtitle = if (!signedIn) "Sign in to sync your library" else if (lastSync == 0L) "Library, playlists and likes" else "Last synced " +
                    android.text.format.DateUtils.getRelativeTimeSpanString(lastSync, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS),
            ) { g.syncAccount() }
            CardDivider(start = 58.dp)
            SwitchRow("Sync automatically", autoSync, GlowPrefs::setAutoSync, icon = Icons.Rounded.Autorenew, subtitle = "When you come back to the app after a while. You can also pull down on Library.")
        }
        GroupLabel("Downloads")
        val quality0 by AppSettings.downloadQuality.collectAsStateWithLifecycle()
        val downloadLiked0 by GlowPrefs.downloadLiked.collectAsStateWithLifecycle()
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Manage downloads", icon = Icons.Rounded.Download, chevron = true) { g.push(Route.Downloads) }
            CardDivider(start = 58.dp)
            SwitchRow("Download on Wi-Fi only", wifiOnly, AppSettings::setWifiOnlyDownloads, icon = Icons.Rounded.Wifi)
            CardDivider(start = 58.dp)
            SwitchRow("Download songs you like", downloadLiked0, GlowPrefs::setDownloadLiked, icon = Icons.Rounded.Album, subtitle = "Liking a song saves it for offline too")
            CardDivider(start = 58.dp)
            SettingRow("Download quality", icon = Icons.Rounded.GraphicEq, value = quality0.label, chevron = true) { g.push(Route.SettingsPlayback) }
        }
        GroupLabel("Storage")
        Column(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.glass).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text((downloads + songCache + images).formatBytes(), style = GlowType.display.copy(fontSize = 32.sp), color = c.text)
                Spacer(Modifier.width(8.dp))
                Text("used by the app", style = GlowType.bodyRegular, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.glassStrong)) {
                listOf(downloads to c.text, songCache to c.accent, images to Color(0xFF5FB3AD)).forEach { (bytes, color) ->
                    if (bytes > 0) Box(Modifier.weight(bytes.toFloat() / total).fillMaxSize().background(color))
                }
                val rest = 1f - (downloads + songCache + images).toFloat() / total
                if (rest > 0.001f) Spacer(Modifier.weight(rest))
            }
            Spacer(Modifier.height(12.dp))
            listOf(Triple("Downloaded songs", downloads, c.text), Triple("Song cache", songCache, c.accent), Triple("Images", images, Color(0xFF5FB3AD))).forEach { (label, bytes, color) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
                    Spacer(Modifier.width(10.dp))
                    Text(label, style = GlowType.bodyRegular, color = c.text, modifier = Modifier.weight(1f))
                    Text(bytes.formatBytes(), style = GlowType.bodyRegular, color = c.textSecondary)
                }
            }
        }
        GroupLabel("Song cache limit")
        val options = listOf(
            512L shl 20 to "512 MB",
            1L shl 30 to "1 GB",
            2L shl 30 to "2 GB",
            5L shl 30 to "5 GB",
            AppSettings.UNLIMITED_CACHE_LIMIT_BYTES to "No limit",
        )
        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (bytes, label) ->
                GlowChip(label, limit == bytes, pill = true) { AppSettings.setAudioCacheLimitBytes(bytes) }
            }
        }
        Text(
            "Songs you play are kept so they start instantly next time.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        )
        GroupLabel("Image cache limit")
        val imageLimit by GlowPrefs.imageCacheMb.collectAsStateWithLifecycle()
        val loadedLimitMb = remember { (GlowPrefs.storedImageCacheBytes(context) shr 20).toInt() }
        FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(50 to "50 MB", 100 to "100 MB", 250 to "250 MB", 500 to "500 MB", 1024 to "1 GB", 2048 to "2 GB").forEach { (mb, label) ->
                GlowChip(label, imageLimit == mb, pill = true) { GlowPrefs.setImageCacheMb(mb) }
            }
        }
        Text(
            if (imageLimit != loadedLimitMb) "Covers and thumbnails kept on the device. The new limit applies the next time Sonder starts."
            else "Covers and thumbnails kept on the device, so pages load without fetching them again.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        )
        GroupLabel("Clean up")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Clear song cache", titleColor = c.danger) { confirm = "song" }
            CardDivider()
            SettingRow("Clear image cache", titleColor = c.danger) { confirm = "image" }
            CardDivider()
            SettingRow("Clear saved lyrics", titleColor = c.danger) { confirm = "lyrics" }
        }
    }

    confirm?.let { which ->
        GlowDialog({ confirm = null }) {
            Text(
                when (which) { "song" -> "Clear song cache?"; "lyrics" -> "Clear saved lyrics?"; else -> "Clear image cache?" },
                style = GlowType.title, color = c.text)
            Spacer(Modifier.height(8.dp))
            Text(
                when (which) {
                    "song" -> "Songs will stream again the next time you play them. Downloads stay."
                    "lyrics" -> "Lyrics will be fetched again the next time each song plays. Your edits stay."
                    else -> "Covers will load again as you browse."
                },
                style = GlowType.bodyRegular,
                color = c.textSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            PillButton("Clear", Modifier.fillMaxWidth(), height = 48.dp) {
                if (which == "song") {
                    AudioCache.clear { refresh++ }
                } else if (which == "lyrics") {
                    scope.launch(Dispatchers.IO) {
                        com.metrolist.shared.repository.SonderLyricsRepository.clearSaved()
                    }
                } else {
                    scope.launch(Dispatchers.IO) {
                        SingletonImageLoader.get(context).diskCache?.clear()
                        refresh++
                    }
                }
                confirm = null
            }
            Spacer(Modifier.height(8.dp))
            PillButton("Cancel", Modifier.fillMaxWidth(), primary = false, height = 48.dp) { confirm = null }
        }
    }
}

// ---- Streaming quality ----

@Composable
fun StreamingQualityScreen() {
    val c = Glow.colors
    val wifi by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val cell by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val download by AppSettings.downloadQuality.collectAsStateWithLifecycle()
    SettingsPage("Audio quality") {
        GroupLabel("On Wi-Fi")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            AudioQuality.entries.forEachIndexed { i, q ->
                SettingRow(q.label, subtitle = "${q.detail} · ${q.hourly}", onClick = { AppSettings.setAudioQualityWifi(q) }, trailing = { GlowRadio(wifi == q) })
                if (i < AudioQuality.entries.lastIndex) CardDivider()
            }
        }
        GroupLabel("On mobile data")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            AudioQuality.entries.forEachIndexed { i, q ->
                SettingRow(q.label, subtitle = "${q.detail} · ${q.hourly}", onClick = { AppSettings.setAudioQualityCellular(q) }, trailing = { GlowRadio(cell == q) })
                if (i < AudioQuality.entries.lastIndex) CardDivider()
            }
        }
        Text(
            "Higher quality uses more data on mobile networks.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 10.dp),
        )
        // Downloads have a setting of their own; it used to be a row on Storage that stepped to
        // the next option on each tap, so one tap from the default left downloads on Standard.
        GroupLabel("Downloads")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            DownloadQuality.entries.forEachIndexed { i, q ->
                SettingRow(q.label, subtitle = "${q.detail} · ${q.perTrack} a song", onClick = { AppSettings.setDownloadQuality(q) }, trailing = { GlowRadio(download == q) })
                if (i < DownloadQuality.entries.lastIndex) CardDivider()
            }
        }
        Text(
            "Applies to new downloads. Songs already downloaded keep the quality they were saved at.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(22.dp),
        )
    }
}

// ---- Lock screen ----

/**
 * The lock screen player (BitChord v1.12's feature, Sonder's own screen): off by default, and
 * switched on only once "Display over other apps" (and MIUI's two lock screen switches) are
 * granted, so coming back from the system page without granting it leaves it off.
 */
@Composable
fun LockScreenSettingsScreen() {
    val c = Glow.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val on by AppSettings.lockScreenPlayer.collectAsStateWithLifecycle()
    val whenPaused by AppSettings.lockScreenWhenPaused.collectAsStateWithLifecycle()
    val largeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    val largeArt by AppSettings.lockScreenTallArtwork.collectAsStateWithLifecycle()
    val quickActions by AppSettings.lockScreenQuickActions.collectAsStateWithLifecycle()
    val keepAwake by AppSettings.lockScreenKeepAwake.collectAsStateWithLifecycle()
    var access by remember { mutableStateOf(com.music.bitchord.ui.lockscreen.LockScreenAccess.granted(context)) }
    var fullScreen by remember { mutableStateOf(com.music.bitchord.ui.lockscreen.LockScreenFallback.allowed(context)) }
    // Wanted on, still waiting for the access the system page grants.
    var pendingOn by remember { mutableStateOf(false) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                access = com.music.bitchord.ui.lockscreen.LockScreenAccess.granted(context)
                fullScreen = com.music.bitchord.ui.lockscreen.LockScreenFallback.allowed(context)
                if (pendingOn && access) AppSettings.setLockScreenPlayer(true)
                if (access) pendingOn = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val setOn: (Boolean) -> Unit = { want ->
        when {
            !want -> { pendingOn = false; AppSettings.setLockScreenPlayer(false) }
            access -> AppSettings.setLockScreenPlayer(true)
            else -> { pendingOn = true; com.music.bitchord.ui.lockscreen.LockScreenAccess.openNextMissing(context) }
        }
    }

    SettingsPage("Lock screen") {
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow(
                "Lock screen player",
                on,
                setOn,
                subtitle = "The song full screen over the lock screen while music plays. Swipe up to unlock",
            )
        }
        if (!access) {
            Spacer(Modifier.height(10.dp))
            GlassCard(Modifier.padding(horizontal = 20.dp)) {
                SettingRow(
                    "Allow access",
                    subtitle = "Needs \"Display over other apps\" to appear when the screen turns off",
                    onClick = { com.music.bitchord.ui.lockscreen.LockScreenAccess.openNextMissing(context) },
                )
            }
        }
        if (on && access && !fullScreen) {
            Spacer(Modifier.height(10.dp))
            GlassCard(Modifier.padding(horizontal = 20.dp)) {
                SettingRow(
                    "Allow full-screen notifications",
                    subtitle = "Lets the player come up every time, on phones that sometimes block it",
                    onClick = {
                        val pkg = android.net.Uri.fromParts("package", context.packageName, null)
                        val intent = if (android.os.Build.VERSION.SDK_INT >= 34) {
                            Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
                        } else {
                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            .onFailure {
                                runCatching {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            }
                    },
                )
            }
        }
        GroupLabel("Player")
        GlassCard(Modifier.padding(horizontal = 20.dp).graphicsLayer { alpha = if (on) 1f else 0.5f }) {
            SwitchRow("Show while paused", whenPaused, { if (on) AppSettings.setLockScreenWhenPaused(it) }, subtitle = "Also when a song is paused, not only while music plays")
            CardDivider()
            SwitchRow("Large clock", largeClock, { if (on) AppSettings.setLockScreenLargeClock(it) }, subtitle = "The big clock above the artwork, or a smaller one")
            CardDivider()
            SwitchRow("Large artwork", largeArt, { if (on) AppSettings.setLockScreenTallArtwork(it) })
            CardDivider()
            SwitchRow("Torch and Sonder buttons", quickActions, { if (on) AppSettings.setLockScreenQuickActions(it) }, subtitle = "The round buttons either side: the torch, and one that unlocks into the app")
            CardDivider()
            SwitchRow("Keep screen awake", keepAwake, { if (on) AppSettings.setLockScreenKeepAwake(it) }, subtitle = "Stops the screen timing out while the player shows. Uses more battery")
        }
        Text(
            "The player stands over your phone's own lock screen rather than replacing it, so your PIN, pattern and fingerprint still guard the phone. Swipe up or press Back to reach it.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
        )
    }
}

// ---- Last.fm ----

@Composable
fun LastFmScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    val scope = rememberCoroutineScope()
    val username by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val sessionKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val scrobble by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val nowPlaying by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val primaryOnly by AppSettings.lastfmPrimaryArtistOnly.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var signIn by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val connected = sessionKey.isNotBlank()

    SettingsPage("Scrobbling") {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(c.glass), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Link, null, tint = c.text)
            }
            Spacer(Modifier.width(14.dp))
            Text(
                if (connected) "Connected as $username. Every song you play is added to your Last.fm profile."
                else "Scrobbling adds every song you play to your Last.fm profile.",
                style = GlowType.bodyRegular.copy(fontSize = 16.sp),
                color = c.textSecondary,
            )
        }
        if (!connected) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(8.dp))
                // Last.fm's own page: since December 2026 username-and-password sign-in needs a
                // paid key, so the app opens the approval page and waits for the yes.
                Text(
                    if (waiting) "Approve Sonder on the Last.fm page that opened. This finishes by itself once you do."
                    else "You'll approve Sonder on Last.fm's website, then come back here.",
                    style = GlowType.secondary,
                    color = c.textSecondary,
                )
                error?.let { Text(it, style = GlowType.secondary, color = c.danger, modifier = Modifier.padding(top = 10.dp)) }
                Spacer(Modifier.height(16.dp))
                PillButton(if (waiting) "Waiting for Last.fm…" else "Sign in with Last.fm", Modifier.fillMaxWidth(), enabled = !waiting) {
                    error = null
                    signIn?.cancel()
                    signIn = scope.launch {
                        waiting = true
                        try {
                            LastFM.initialize(apiKey = AppSettings.lastfmApiKey.value, secret = AppSettings.lastfmSecret.value)
                            val token = LastFM.getToken().getOrThrow().token
                            g.context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(LastFM.getAuthUrl(token))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                            LastFM.awaitSession(token)
                                .onSuccess { auth ->
                                    AppSettings.setLastfmSessionKey(auth.session.key)
                                    AppSettings.setLastfmUsername(auth.session.name)
                                    AppSettings.setLastfmEnabled(true)
                                    AppSettings.setLastfmScrobbleEnabled(true)
                                }
                                .onFailure { error = it.message ?: "Couldn't sign in" }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Couldn't open Last.fm"
                        } finally {
                            waiting = false
                        }
                    }
                }
                if (waiting) {
                    Spacer(Modifier.height(10.dp))
                    PillButton("Cancel", Modifier.fillMaxWidth(), primary = false, height = 48.dp) {
                        signIn?.cancel()
                        waiting = false
                    }
                }
            }
        }
        GroupLabel(if (connected) "Scrobbling" else "After connecting")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Scrobble songs", scrobble, AppSettings::setLastfmScrobbleEnabled)
            CardDivider()
            SwitchRow("Show \"Now playing\"", nowPlaying, AppSettings::setLastfmNowPlaying)
            CardDivider()
            SwitchRow("Main artist only", primaryOnly, AppSettings::setLastfmPrimaryArtistOnly, subtitle = "Leave featured artists out of scrobbles")
        }
        if (connected) {
            Spacer(Modifier.height(16.dp))
            PillButton("Disconnect Last.fm", Modifier.padding(horizontal = 20.dp).fillMaxWidth(), danger = true, height = 48.dp) {
                AppSettings.setLastfmSessionKey("")
                AppSettings.setLastfmUsername("")
                AppSettings.setLastfmEnabled(false)
            }
        }
        ScrobbleRulesSection()
    }
}


// ---- Equalizer & audio ----

@Composable
fun EqualizerScreen() {
    val c = Glow.colors
    val enabled by AppSettings.equalizerEnabled.collectAsStateWithLifecycle()
    val bands by AppSettings.equalizerBands.collectAsStateWithLifecycle()
    val preset by AppSettings.equalizerPreset.collectAsStateWithLifecycle()
    val speed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val normalize by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val skipSilence by AppSettings.skipSilence.collectAsStateWithLifecycle()
    val crossfade by AppSettings.crossfadeSeconds.collectAsStateWithLifecycle()
    val presets = listOf(
        EqualizerPreset.FLAT, EqualizerPreset.BASS_BOOST, EqualizerPreset.VOCAL, EqualizerPreset.ROCK,
        EqualizerPreset.ELECTRONIC, EqualizerPreset.HIP_HOP, EqualizerPreset.JAZZ, EqualizerPreset.CLASSICAL,
        EqualizerPreset.ACOUSTIC, EqualizerPreset.LOUDNESS, EqualizerPreset.LATE_NIGHT, EqualizerPreset.SMALL_SPEAKERS,
    )
    SettingsPage("Equalizer & audio", glow = true, actions = {
        IconTap(Icons.Rounded.Refresh, "Reset") {
            AppSettings.setEqualizerPreset(EqualizerPreset.FLAT)
            AppSettings.setPlaybackSpeed(1f)
        }
    }) {
        Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.glass).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Equalizer", style = GlowType.title.copy(fontSize = 22.sp), color = c.text, modifier = Modifier.weight(1f))
                GlowSwitch(enabled, {
                    AppSettings.setEqualizerEnabled(it)
                    if (it) AppSettings.setEqualizerMode(com.music.bitchord.data.settings.EqualizerMode.MANUAL)
                })
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets + EqualizerPreset.CUSTOM) { p ->
                    GlowChip(p.label(), preset == p) {
                        if (p != EqualizerPreset.CUSTOM) {
                            AppSettings.setEqualizerEnabled(true)
                            AppSettings.setEqualizerMode(com.music.bitchord.data.settings.EqualizerMode.MANUAL)
                            AppSettings.setEqualizerPreset(p)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().height(260.dp)) {
                bands.forEachIndexed { i, db ->
                    BandSlider(
                        db = db,
                        hz = EqLayout.MANUAL_BANDS_HZ[i],
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                    ) { value ->
                        AppSettings.setEqualizerMode(com.music.bitchord.data.settings.EqualizerMode.MANUAL)
                        AppSettings.setEqualizerBands(bands.toMutableList().also { it[i] = value })
                    }
                }
            }
        }
        GroupLabel("Playback")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row {
                    Text("Tempo", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
                    Text("%.2f×".format(speed), style = GlowType.body.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp), color = c.text)
                }
                GlowSlider(
                    value = speed,
                    onValueChange = { AppSettings.setPlaybackSpeed((it * 20).roundToInt() / 20f) },
                    valueRange = 0.5f..2f,
                )
            }
            CardDivider()
            SwitchRow("Normalize volume", normalize, AppSettings::setLoudnessNormalization, subtitle = "Keep songs at a similar loudness")
            CardDivider()
            SwitchRow("Skip silence", skipSilence, AppSettings::setSkipSilence, subtitle = "Trim quiet gaps in songs")
            CardDivider()
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Crossfade", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text)
                        Text(if (crossfade == 0) "Off" else "$crossfade s between songs", style = GlowType.secondary, color = c.textSecondary)
                    }
                    GlowSwitch(crossfade > 0, { AppSettings.setCrossfadeSeconds(if (it) 4 else 0) })
                }
                if (crossfade > 0) {
                    GlowSlider(
                        value = crossfade.toFloat(),
                        onValueChange = { AppSettings.setCrossfadeSeconds(it.roundToInt()) },
                        valueRange = 1f..12f,
                        steps = 10,
                    )
                }
            }
        }
    }
}

/** One vertical band: dB label on top, the fader, the frequency below. */
@Composable
private fun BandSlider(db: Float, hz: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    val c = Glow.colors
    val range = EqLayout.MANUAL_RANGE_DB
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%+.0f".format(db).replace("+0", "0") + " dB", style = GlowType.caption.copy(fontSize = 11.sp), color = c.textSecondary, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .width(36.dp)
                .dpadAdjust(
                    enabled = enabled,
                    vertical = true,
                    onDecrease = { onChange((db - 0.5f).coerceIn(-range, range)) },
                    onIncrease = { onChange((db + 0.5f).coerceIn(-range, range)) },
                )
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectVerticalDragGestures { change, _ ->
                        val f = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                        onChange(((f * 2 - 1) * range * 2).roundToInt() / 2f)
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            val h = maxHeight
            val frac = (db / range + 1) / 2
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                drawLine(c.glassStrong, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                val mid = size.height / 2
                val y = size.height * (1 - frac)
                drawLine(if (enabled) c.text else c.textTertiary, Offset(x, mid), Offset(x, y), strokeWidth = 4.dp.toPx())
                drawLine(c.textTertiary, Offset(x - 8.dp.toPx(), mid), Offset(x + 8.dp.toPx(), mid), strokeWidth = 1.dp.toPx())
            }
            Box(
                Modifier
                    .offset(y = (h - 26.dp) * (1 - frac))
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (enabled) c.text else c.textTertiary),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(if (hz >= 1000) "${(hz / 1000).let { if (it % 1 == 0f) it.toInt().toString() else "%.1f".format(it) }}k" else hz.toInt().toString(), style = GlowType.caption.copy(fontSize = 12.sp), color = c.textSecondary)
    }
}

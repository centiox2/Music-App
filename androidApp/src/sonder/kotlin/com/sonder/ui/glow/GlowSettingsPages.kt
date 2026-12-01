package com.sonder.ui.glow

import com.metrolist.shared.storage.imageCacheLimitOptions
import com.metrolist.shared.storage.ResizableImageDiskCache
import android.content.Context
import kotlinx.coroutines.delay
import com.sonder.backend.data.SonderBackupImport
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import com.metrolist.android.BuildConfig
import com.metrolist.android.backup.AutomaticBackupWorker
import com.metrolist.android.backup.BackupRestoreManager
import com.metrolist.android.playback.AudioCacheManager
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.android.ui.screens.settings.DiscordLoginFlow
import com.metrolist.shared.api.lastfm.LastFM
import com.metrolist.shared.api.listenbrainz.ListenBrainz
import com.metrolist.shared.backup.AutoBackupFrequency
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.discord.DiscordRpcManager
import com.metrolist.shared.equalizer.EqualizerPreset
import com.metrolist.shared.equalizer.EqualizerProfiles
import com.metrolist.shared.scrobble.ScrobbleProvider
import com.metrolist.shared.scrobble.ScrobbleSessions
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.storage.SongCacheLimitsMb
import com.sonder.backend.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

// Metrolist's hand-drawn settings pages, redone in Cover Glow's style over the same managers.

private fun bytes(context: android.content.Context, size: Long): String = Formatter.formatShortFileSize(context, size)

/** A sheet asking to confirm something that can't be undone. */
@Composable
private fun ConfirmSheet(title: String, message: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = Glow.colors
    GlowSheet(onDismiss) {
        Text(title, style = GlowType.title, color = c.text)
        Text(message, style = GlowType.bodyRegular, color = c.textSecondary, modifier = Modifier.padding(vertical = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Cancel", Modifier.weight(1f), primary = false, height = 48.dp, onClick = onDismiss)
            PillButton(action, Modifier.weight(1f), danger = true, height = 48.dp) {
                onDismiss()
                onConfirm()
            }
        }
    }
}

// ---- Storage ----

@Composable
fun GlowStoragePage() {
    val g = LocalGlow.current
    val c = Glow.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioCache = koinInject<AudioCacheManager>()
    val saved by Downloads.saved.collectAsState()
    var downloadBytes by remember { mutableLongStateOf(0L) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var imageBytes by remember { mutableLongStateOf(0L) }
    var revision by remember { mutableIntStateOf(0) }
    var cacheLimit by remember { mutableIntStateOf(Settings.shared.maxSongCacheSize) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var pickLimit by remember { mutableStateOf(false) }
    var imageLimit by remember { mutableIntStateOf(Settings.shared.maxImageCacheSize) }
    var pickImageLimit by remember { mutableStateOf(false) }
    LaunchedEffect(revision, saved.size) {
        downloadBytes = audioCache.getDownloadSizeBytes()
        cacheBytes = audioCache.getCacheSizeBytes()
        imageBytes = withContext(Dispatchers.IO) { context.imageLoader.diskCache?.size ?: 0L }
    }
    fun limitLabel(mb: Int) = when {
        mb < 0 -> "No limit"
        mb == 0 -> "Off"
        else -> bytes(context, mb * 1024L * 1024L)
    }

    SettingsPage("Downloads & storage") {
        GroupLabel("Downloads")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Downloaded songs", subtitle = bytes(context, downloadBytes), value = "${saved.size}", chevron = true) { g.push(Route.Downloads) }
            CardDivider()
            SwitchRow(
                "Download songs you like",
                Settings.shared.autoDownloadOnLike,
                { Settings.shared.autoDownloadOnLike = it },
                subtitle = "Liking a song also saves it to this phone",
            )
            CardDivider()
            SettingRow("Delete all downloads", titleColor = c.danger, onClick = { confirm = "downloads" })
        }
        GroupLabel("Song cache")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Cache size", subtitle = "Songs you've played are kept to replay without data", value = limitLabel(cacheLimit), chevron = true) { pickLimit = true }
            CardDivider()
            SettingRow("Clear song cache", subtitle = bytes(context, cacheBytes) + " used", onClick = { confirm = "cache" })
        }
        GroupLabel("Pictures")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Cache size", subtitle = "Covers and photos kept so they load without data", value = limitLabel(imageLimit), chevron = true) { pickImageLimit = true }
            CardDivider()
            SettingRow("Clear picture cache", subtitle = bytes(context, imageBytes) + " used", onClick = { confirm = "images" })
        }
    }

    if (pickLimit) {
        GlowSheet({ pickLimit = false }) {
            Text("Song cache size", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            (SongCacheLimitsMb + -1).forEach { mb ->
                SettingRow(limitLabel(mb), onClick = {
                    pickLimit = false
                    cacheLimit = mb
                    Settings.shared.maxSongCacheSize = mb
                    scope.launch {
                        audioCache.enforceCacheLimit()
                        revision++
                    }
                }, trailing = { GlowRadio(cacheLimit == mb) })
            }
        }
    }
    if (pickImageLimit) {
        GlowSheet({ pickImageLimit = false }) {
            Text("Picture cache size", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            imageCacheLimitOptions(imageLimit).forEach { mb ->
                SettingRow(limitLabel(mb), onClick = {
                    pickImageLimit = false
                    imageLimit = mb
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            (context.imageLoader.diskCache as? ResizableImageDiskCache)?.resize(mb.coerceAtLeast(0) * 1024L * 1024L)
                            Settings.shared.maxImageCacheSize = mb
                        }
                        revision++
                    }
                }, trailing = { GlowRadio(imageLimit == mb) })
            }
        }
    }
    when (confirm) {
        "downloads" -> ConfirmSheet("Delete all downloads?", "Every downloaded song is removed from this phone. They stay in your library.", "Delete", { confirm = null }) {
            scope.launch {
                Downloads.deleteAll(context)
                revision++
            }
        }
        "cache" -> ConfirmSheet("Clear song cache?", "Songs you've played will stream again next time.", "Clear", { confirm = null }) {
            scope.launch {
                audioCache.clearCache()
                revision++
            }
        }
        "images" -> ConfirmSheet("Clear picture cache?", "Covers and photos load again as you browse.", "Clear", { confirm = null }) {
            scope.launch {
                withContext(Dispatchers.IO) { context.imageLoader.diskCache?.clear() }
                context.imageLoader.memoryCache?.clear()
                revision++
            }
        }
    }
}

// ---- Backup & restore ----

@Composable
fun GlowBackupPage() {
    val g = LocalGlow.current
    val c = Glow.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = koinInject<MusicDatabase>()
    val manager = remember(database) { BackupRestoreManager(context.applicationContext, database) }
    var busy by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var auto by remember { mutableStateOf(Settings.shared.autoBackupEnabled) }
    var frequency by remember { mutableStateOf(Settings.shared.autoBackupFrequency) }
    var pickFrequency by remember { mutableStateOf(false) }
    LaunchedEffect(auto, frequency) {
        AutomaticBackupWorker.schedule(
            context.applicationContext,
            auto,
            runCatching { AutoBackupFrequency.fromSetting(frequency) }.getOrDefault(AutoBackupFrequency.WEEKLY),
        )
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = manager.backup(uri).isSuccess
                busy = false
                g.notify(if (ok) "Backup saved" else "Couldn't save the backup")
            }
        }
    }
    // Backups from Sonder before Metrolist are its own JSON; they're added to what's here.
    var oldSonder by remember { mutableStateOf(false) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        oldSonder = uri != null && SonderBackupImport.isSonderBackup(context, uri)
        restoreUri = uri
    }
    fun frequencyLabel(value: String) = when (value) {
        AutoBackupFrequency.DAILY.name -> "Every day"
        AutoBackupFrequency.MONTHLY.name -> "Every month"
        else -> "Every week"
    }

    SettingsPage("Backup & restore") {
        Text(
            "A backup holds your library, playlists, history and settings in one file.",
            style = GlowType.bodyRegular.copy(fontSize = 16.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow(if (busy) "Working…" else "Back up now", subtitle = "Save a backup file anywhere you like", onClick = {
                if (!busy) create.launch("Sonder-${DateFormat.getDateInstance().format(Date()).replace(Regex("[^0-9A-Za-z]+"), "-")}.zip")
            })
            CardDivider()
            SettingRow("Restore", subtitle = "Replace what's on this phone with a backup", onClick = {
                if (!busy) open.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "*/*"))
            })
        }
        GroupLabel("Automatic")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Back up automatically", auto, {
                auto = it
                Settings.shared.autoBackupEnabled = it
            }, subtitle = "Kept in the app's own storage")
            if (auto) {
                CardDivider()
                SettingRow("How often", value = frequencyLabel(frequency), chevron = true) { pickFrequency = true }
            }
        }
    }

    if (pickFrequency) {
        GlowSheet({ pickFrequency = false }) {
            Text("How often", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            AutoBackupFrequency.entries.forEach { f ->
                SettingRow(frequencyLabel(f.name), onClick = {
                    frequency = f.name
                    Settings.shared.autoBackupFrequency = f.name
                    pickFrequency = false
                }, trailing = { GlowRadio(frequency == f.name) })
            }
        }
    }
    restoreUri?.takeIf { oldSonder }?.let { uri ->
        ConfirmSheet(
            "Restore this Sonder backup?",
            "Your listening statistics, recent plays, search history and look are added to this phone. Sonder restarts when it's done.",
            "Restore",
            { restoreUri = null },
        ) {
            scope.launch {
                busy = true
                val result = runCatching { SonderBackupImport.import(context.applicationContext, uri, database) }
                busy = false
                result.onSuccess {
                    g.notify("Restored ${"%,d".format(it.plays)} plays of ${"%,d".format(it.songs)} songs")
                    delay(1200)
                    restartApp(context)
                }.onFailure { g.notify("Couldn't restore: ${it.message ?: "unreadable backup"}") }
            }
        }
    }
    restoreUri?.takeUnless { oldSonder }?.let { uri ->
        ConfirmSheet(
            "Restore this backup?",
            "Your library, playlists and settings on this phone are replaced. Sonder restarts when it's done.",
            "Restore",
            { restoreUri = null },
        ) {
            scope.launch {
                busy = true
                val result = manager.restore(uri)
                busy = false
                result.exceptionOrNull()?.let { g.notify("Couldn't restore: ${it.message ?: "unreadable backup"}") }
            }
        }
    }
}

// ---- About ----

@Composable
fun GlowAboutPage() {
    val c = Glow.colors
    val context = LocalContext.current
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    SettingsPage("About") {
        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Sonder", style = GlowType.display.copy(fontSize = 34.sp), color = c.text)
            Text("Version ${BuildConfig.VERSION_NAME}", style = GlowType.secondary, color = c.textSecondary)
        }
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Built on Metrolist", subtitle = "The YouTube Music engine under Sonder", chevron = true) { open("https://github.com/MetrolistGroup/Metrolist") }
            CardDivider()
            SettingRow("Licence", subtitle = "GNU General Public License v3.0", chevron = true) { open("https://www.gnu.org/licenses/gpl-3.0.html") }
        }
        Text(
            "Not affiliated with YouTube or Google.",
            style = GlowType.caption.copy(fontSize = 12.sp),
            color = c.textTertiary,
            modifier = Modifier.padding(20.dp),
        )
    }
}

// ---- Integrations ----

@Composable
fun GlowIntegrationsPage() {
    val g = LocalGlow.current
    val c = Glow.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lastFm = ScrobbleSessions.current(ScrobbleProvider.LAST_FM)
    val listenBrainz = ScrobbleSessions.current(ScrobbleProvider.LISTEN_BRAINZ)
    val discordUser by DiscordRpcManager.currentUser.collectAsState()
    var login by remember { mutableStateOf<ScrobbleProvider?>(null) }
    var settingsRevision by remember { mutableIntStateOf(0) }
    settingsRevision.let { }

    SettingsPage("Integrations") {
        GroupLabel("Last.fm")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            if (lastFm == null) {
                SettingRow("Connect Last.fm", subtitle = "Scrobble what you play", chevron = true) { login = ScrobbleProvider.LAST_FM }
            } else {
                SettingRow("Signed in", value = lastFm.account)
                CardDivider()
                SwitchRow("Scrobble", Settings.shared.lastFmEnabled, { Settings.shared.lastFmEnabled = it; settingsRevision++ })
                CardDivider()
                SwitchRow("Show what's playing now", Settings.shared.lastFmUseNowPlaying, { Settings.shared.lastFmUseNowPlaying = it; settingsRevision++ })
                CardDivider()
                SettingRow("Disconnect", titleColor = c.danger, onClick = { scope.launch { ScrobbleSessions.disconnect(ScrobbleProvider.LAST_FM) } })
            }
        }
        GroupLabel("ListenBrainz")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            if (listenBrainz == null) {
                SettingRow("Connect ListenBrainz", subtitle = "Submit listens with your user token", chevron = true) { login = ScrobbleProvider.LISTEN_BRAINZ }
            } else {
                SettingRow("Signed in", value = listenBrainz.account)
                CardDivider()
                SwitchRow("Submit listens", Settings.shared.listenBrainzEnabled, { Settings.shared.listenBrainzEnabled = it; settingsRevision++ })
                CardDivider()
                SwitchRow("Show what's playing now", Settings.shared.listenBrainzUseNowPlaying, { Settings.shared.listenBrainzUseNowPlaying = it; settingsRevision++ })
                CardDivider()
                SettingRow("Disconnect", titleColor = c.danger, onClick = { scope.launch { ScrobbleSessions.disconnect(ScrobbleProvider.LISTEN_BRAINZ) } })
            }
        }
        GroupLabel("Discord")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            val user = discordUser
            if (user == null) {
                SettingRow("Connect Discord", subtitle = "Show what you're listening to on your profile", chevron = true, onClick = {
                    runCatching { DiscordRpcManager.auth.createSession() }
                        .onSuccess { session ->
                            DiscordLoginFlow.start(session)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(session.authorizeUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }.onFailure {
                                DiscordLoginFlow.clear()
                                g.notify("No browser to open Discord's sign-in")
                            }
                        }
                        .onFailure { g.notify("Couldn't start Discord sign-in") }
                })
            } else {
                SettingRow("Signed in", value = user.name.ifBlank { user.username })
                CardDivider()
                SwitchRow("Show on Discord", Settings.shared.enableDiscordIntegration, { Settings.shared.enableDiscordIntegration = it; settingsRevision++ })
                CardDivider()
                SettingRow("Sign out", titleColor = c.danger, onClick = {
                    DiscordRpcManager.logout()
                    Settings.shared.discordUsername = ""
                    Settings.shared.discordName = ""
                    Settings.shared.discordAvatar = ""
                })
            }
        }
    }

    login?.let { provider -> ScrobbleLoginSheet(provider) { login = null } }
}

@Composable
private fun ScrobbleLoginSheet(provider: ScrobbleProvider, onDone: () -> Unit) {
    val c = Glow.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLastFm = provider == ScrobbleProvider.LAST_FM
    var username by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var server by remember { mutableStateOf(ListenBrainz.DEFAULT_API_ROOT) }
    var error by remember { mutableStateOf<String?>(null) }
    var connecting by remember { mutableStateOf(false) }
    GlowSheet(onDone) {
        Text(if (isLastFm) "Connect Last.fm" else "Connect ListenBrainz", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 10.dp))
        if (isLastFm) {
            GlowTextField(username, { username = it }, label = "Username")
            Spacer(Modifier.height(10.dp))
            GlowTextField(secret, { secret = it }, label = "Password", password = true)
        } else {
            GlowTextField(secret, { secret = it }, label = "User token", password = true)
            Spacer(Modifier.height(10.dp))
            GlowTextField(server, { server = it }, label = "Server")
            Spacer(Modifier.height(6.dp))
            Text(
                "Find your token on listenbrainz.org under Settings.",
                style = GlowType.secondary,
                color = c.textSecondary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }
        error?.let { Text(it, style = GlowType.secondary, color = c.danger, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(14.dp))
        PillButton(
            if (connecting) "Connecting…" else "Connect",
            Modifier.fillMaxWidth(),
            height = 48.dp,
            enabled = !connecting && secret.isNotBlank() && (!isLastFm || username.isNotBlank()),
        ) {
            connecting = true
            error = null
            scope.launch {
                if (isLastFm) {
                    LastFM.getMobileSession(GlobalYouTube.client, username.trim(), secret)
                        .onSuccess { response ->
                            val session = response.session
                            if (session == null) {
                                error = "Last.fm didn't accept that sign-in"
                            } else {
                                ScrobbleSessions.connectLastFm(session.name, session.key)
                                onDone()
                            }
                        }
                        .onFailure { error = "Couldn't sign in. Check the username and password." }
                } else {
                    val root = ListenBrainz.normalizeApiRoot(server)
                    if (root == null) {
                        error = "That server address isn't valid"
                    } else {
                        ListenBrainz.validateToken(GlobalYouTube.client, secret.trim(), root)
                            .onSuccess { user ->
                                ScrobbleSessions.connectListenBrainz(user.username, secret.trim(), root)
                                onDone()
                            }
                            .onFailure { error = "ListenBrainz didn't accept that token" }
                    }
                }
                connecting = false
            }
        }
        if (isLastFm) {
            Spacer(Modifier.height(8.dp))
            PillButton("Create an account", Modifier.fillMaxWidth(), primary = false, height = 44.dp) {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.last.fm/join")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

// ---- Equalizer ----

private const val EQ_RANGE_DB = 12f

private val PresetLabels = mapOf(
    EqualizerPreset.FLAT to "Flat",
    EqualizerPreset.COMMUTE to "Commute",
    EqualizerPreset.BASS to "Bass",
    EqualizerPreset.TREBLE to "Treble",
    EqualizerPreset.VOCAL to "Vocal",
    EqualizerPreset.POP to "Pop",
    EqualizerPreset.ROCK to "Rock",
    EqualizerPreset.ELECTRONIC to "Electronic",
    EqualizerPreset.ACOUSTIC to "Acoustic",
    EqualizerPreset.LOUDNESS to "Loudness",
    EqualizerPreset.V_SHAPE to "V-shape",
)

@Composable
fun GlowEqualizerPage() {
    val c = Glow.colors
    val connection = koinInject<PlayerConnection>()
    var revision by remember { mutableIntStateOf(0) }
    revision.let { }
    val enabled = EqualizerProfiles.isEnabled
    val active = EqualizerProfiles.activeProfile
    val saved = EqualizerProfiles.profiles.filter { it.source != "preset" }
    fun changed() {
        revision++
        connection.applyAudioPreferences()
    }

    SettingsPage("Equalizer", glow = true) {
        Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.glass).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Equalizer", style = GlowType.title.copy(fontSize = 22.sp), color = c.text, modifier = Modifier.weight(1f))
                GlowSwitch(enabled, {
                    EqualizerProfiles.setEnabled(it)
                    if (it) EqualizerProfiles.ensureDefaultProfile()
                    changed()
                })
            }
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EqualizerPreset.entries) { p ->
                    GlowChip(PresetLabels[p] ?: p.name, active?.id == p.profileId) {
                        EqualizerProfiles.setEnabled(true)
                        EqualizerProfiles.activatePreset(p, PresetLabels[p] ?: p.name)
                        changed()
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            val bands = active?.bands.orEmpty()
            if (bands.isNotEmpty() && bands.size <= 12) {
                Row(Modifier.fillMaxWidth().height(260.dp)) {
                    bands.forEachIndexed { i, band ->
                        BandSlider(
                            db = band.gain.toFloat(),
                            hz = band.frequency.toFloat(),
                            enabled = enabled,
                            modifier = Modifier.weight(1f),
                        ) { value ->
                            val profile = EqualizerProfiles.activeProfile ?: return@BandSlider
                            EqualizerProfiles.editCurrent(
                                profile.copy(bands = profile.bands.mapIndexed { j, b -> if (j == i) b.copy(gain = value.toDouble()) else b }),
                            )
                            changed()
                        }
                    }
                }
            } else if (active != null) {
                Text("${active.name}: ${bands.size} bands", style = GlowType.secondary, color = c.textSecondary)
            }
        }
        if (saved.isNotEmpty()) {
            GroupLabel("Your profiles")
            GlassCard(Modifier.padding(horizontal = 20.dp)) {
                saved.forEachIndexed { i, profile ->
                    SettingRow(profile.name, subtitle = "${profile.bands.size} bands", onClick = {
                        EqualizerProfiles.setEnabled(true)
                        EqualizerProfiles.setActive(profile.id)
                        changed()
                    }, trailing = { GlowRadio(active?.id == profile.id) })
                    if (i < saved.lastIndex) CardDivider()
                }
            }
        }
    }
}

/** One vertical band: dB label on top, the fader, the frequency below. */
@Composable
private fun BandSlider(db: Float, hz: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    val c = Glow.colors
    val range = EQ_RANGE_DB
    val shown = db.coerceIn(-range, range)
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("%+.0f".format(shown).replace("+0", "0"), style = GlowType.caption.copy(fontSize = 11.sp), color = c.textSecondary, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .width(32.dp)
                .dpadAdjust(
                    enabled = enabled,
                    vertical = true,
                    onDecrease = { onChange((shown - 0.5f).coerceIn(-range, range)) },
                    onIncrease = { onChange((shown + 0.5f).coerceIn(-range, range)) },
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
            val frac = (shown / range + 1) / 2
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2
                drawLine(c.glassStrong, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                val mid = size.height / 2
                val y = size.height * (1 - frac)
                drawLine(if (enabled) c.text else c.textTertiary, Offset(x, mid), Offset(x, y), strokeWidth = 4.dp.toPx())
                drawLine(c.textTertiary, Offset(x - 8.dp.toPx(), mid), Offset(x + 8.dp.toPx(), mid), strokeWidth = 1.dp.toPx())
            }
            Box(
                Modifier
                    .offset(y = (h - 24.dp) * (1 - frac))
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (enabled) c.text else c.textTertiary),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (hz >= 1000) "${(hz / 1000).let { if (it % 1 == 0f) it.toInt().toString() else "%.1f".format(it) }}k" else hz.toInt().toString(),
            style = GlowType.caption.copy(fontSize = 11.sp),
            color = c.textSecondary,
            maxLines = 1,
        )
    }
}

/** Starts Sonder afresh, so settings written straight to storage are read again. */
private fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Runtime.getRuntime().exit(0)
}

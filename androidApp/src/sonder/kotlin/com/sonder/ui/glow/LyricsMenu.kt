/*
 * The lyrics menu, over Metrolist's lyrics (https://github.com/metrolistgroup/metrolist, GPL-3.0):
 * what is showing and where it came from, quick switches for translation and romanization,
 * timing, and the actions Metrolist's own menu has (sources, refetch, edit), drawn as Cover Glow.
 */
package com.sonder.ui.glow

import kotlin.math.roundToInt
import com.metrolist.shared.settings.LyricsTextSizeRange
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Abc
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.brand_better_lyrics
import com.metrolist.shared.generated.resources.brand_kugou
import com.metrolist.shared.generated.resources.brand_lrcred
import com.metrolist.shared.generated.resources.brand_lrclib
import com.metrolist.shared.generated.resources.brand_lyprio
import com.metrolist.shared.generated.resources.brand_paxsenix
import com.metrolist.shared.generated.resources.brand_unison
import com.metrolist.shared.generated.resources.lyrics_provider_user
import com.metrolist.shared.generated.resources.lyrics_youtube_captions
import com.metrolist.shared.generated.resources.youtube_music
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import com.metrolist.shared.model.LyricsTimingKind
import com.metrolist.shared.repository.LyricsProviderGroup
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource

@Composable
fun LyricsMenuSheet(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val c = Glow.colors
    val pvm = rememberPlayerViewModel()
    val ui by pvm.uiState.collectAsStateWithLifecycle()
    val song = ui.currentSong
    val glowSong = g.player.song
    val clipboard = LocalClipboardManager.current
    val close: (() -> Unit) -> Unit = { action -> onDismiss(); action() }
    if (song == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val hasLyrics = ui.lyrics.isNotEmpty()
    val timing = lyricsTimingLabel(ui.lyrics)

    GlowSheet(onDismiss, color = playerSheetColor(glowSong?.thumbnailUrl)) {
        // What's showing, and where it came from.
        Row(verticalAlignment = Alignment.CenterVertically) {
            SquareCover(song.thumbnail, Modifier.size(52.dp), radius = 10.dp, px = 160)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, style = GlowType.body, color = c.text, maxLines = 1)
                Text(
                    when {
                        ui.isLyricsLoading -> "Looking for lyrics…"
                        !hasLyrics -> "No lyrics found"
                        else -> listOfNotNull(ui.lyricsProvider?.let { "From $it" }, timing.ifEmpty { null }).joinToString(" · ")
                    },
                    style = GlowType.secondary,
                    color = c.textSecondary,
                    maxLines = 1,
                )
            }
            IconTap(Icons.Rounded.Settings, "Lyrics settings", iconSize = 22.dp) {
                close { g.playerOpen = false; g.push(Route.MetroSettings(SettingsPageId.LYRICS)) }
            }
        }

        // The switches people reach for while listening.
        if (hasLyrics) {
            Spacer(Modifier.height(14.dp))
            val romanizeAsMain = Settings.shared.isLyricsRomanizationActive && Settings.shared.lyricsRomanizeAsMain
            val romanizeOn = if (romanizeAsMain) Settings.shared.lyricsShowOriginalLyrics else Settings.shared.lyricsRomanizationEnabled
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleTile(Icons.Rounded.Translate, "Translate", translationsShowing(pvm), Modifier.weight(1f)) {
                    toggleLyricsTranslation(g, pvm)
                }
                ToggleTile(Icons.Rounded.Abc, if (romanizeAsMain) "Original" else "Romanize", romanizeOn, Modifier.weight(1f)) {
                    if (romanizeAsMain) {
                        Settings.shared.lyricsShowOriginalLyrics = !romanizeOn
                    } else {
                        Settings.shared.lyricsRomanizationEnabled = !romanizeOn
                    }
                }
                ToggleTile(Icons.Rounded.BlurOn, "Blur", Settings.shared.lyricsProgressiveBlur, Modifier.weight(1f)) {
                    Settings.shared.lyricsProgressiveBlur = !Settings.shared.lyricsProgressiveBlur
                }
            }
        }

        // Timing, for this song: lines early or late by a tenth of a second at a time.
        if (hasLyrics && timing != "Plain text") {
            Spacer(Modifier.height(14.dp))
            val offset = ui.lyricsOffsetMs
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.glass)
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Timing", style = GlowType.body, color = c.text)
                    Text(
                        when {
                            offset == 0 -> "In sync"
                            offset > 0 -> "Lyrics %.1f s earlier".format(offset / 1000f)
                            else -> "Lyrics %.1f s later".format(-offset / 1000f)
                        },
                        style = GlowType.secondary,
                        color = c.textSecondary,
                    )
                }
                if (offset != 0) TextAction("Reset") { pvm.setLyricsOffset(song.id, 0) }
                IconTap(Icons.Rounded.Remove, "Show lyrics later", size = 40.dp) {
                    pvm.setLyricsOffset(song.id, (offset - OFFSET_STEP_MS).coerceAtLeast(-MAX_OFFSET_MS))
                }
                IconTap(Icons.Rounded.Add, "Show lyrics earlier", size = 40.dp) {
                    pvm.setLyricsOffset(song.id, (offset + OFFSET_STEP_MS).coerceAtMost(MAX_OFFSET_MS))
                }
            }
        }

        // Text size and line spacing, the same values pinching the lyrics changes.
        if (hasLyrics) {
            Spacer(Modifier.height(10.dp))
            val size = Settings.shared.lyricsTextSize
            val spacing = Settings.shared.lyricsLineSpacing
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.glass)) {
                StepRow(
                    "Text size",
                    "${size.roundToInt()}",
                    changed = size != DEFAULT_TEXT_SIZE,
                    onReset = { Settings.shared.lyricsTextSize = DEFAULT_TEXT_SIZE },
                    onMinus = { Settings.shared.lyricsTextSize = (size - TEXT_SIZE_STEP).coerceIn(LyricsTextSizeRange) },
                    onPlus = { Settings.shared.lyricsTextSize = (size + TEXT_SIZE_STEP).coerceIn(LyricsTextSizeRange) },
                )
                Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(c.divider))
                StepRow(
                    "Line spacing",
                    "%.1f×".format(spacing),
                    changed = spacing != DEFAULT_LINE_SPACING,
                    onReset = { Settings.shared.lyricsLineSpacing = DEFAULT_LINE_SPACING },
                    onMinus = { Settings.shared.lyricsLineSpacing = stepSpacing(spacing, -1) },
                    onPlus = { Settings.shared.lyricsLineSpacing = stepSpacing(spacing, +1) },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        MenuRow(Icons.Rounded.LibraryMusic, "Choose lyrics", value = ui.lyricsProvider) { close { g.lyricsSearchOpen = true } }
        MenuRow(Icons.Rounded.Refresh, "Fetch again") {
            close {
                pvm.loadLyrics(
                    songId = song.id,
                    title = ui.lyricsQueryTitle ?: song.title,
                    artist = ui.lyricsQueryArtist ?: song.artists.joinToString { it.name },
                    duration = song.duration,
                    album = song.album,
                    skipCache = true,
                    forceAiTranslation = ui.manualAiTranslationEnabled,
                )
            }
        }
        MenuRow(Icons.Rounded.Edit, if (hasLyrics) "Edit lyrics" else "Write lyrics") { close { g.lyricsEditorOpen = true } }
        if (hasLyrics) {
            MenuRow(Icons.Rounded.ContentCopy, "Copy lyrics") {
                close {
                    clipboard.setText(AnnotatedString(ui.lyrics.joinToString("\n") { it.text }))
                    g.notify("Lyrics copied")
                }
            }
        }
        if (glowSong != null) MenuRow(Icons.Rounded.MoreHoriz, "Song options") { close { g.openSongMenu(glowSong, fromPlayer = true) } }
    }
}

@Composable
private fun ToggleTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Glow.colors
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (on) c.text else c.glass)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (on) c.base else c.text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = GlowType.body, color = if (on) c.base else c.text, maxLines = 1)
    }
}

private const val OFFSET_STEP_MS = 100
private const val MAX_OFFSET_MS = 10_000

/**
 * Choosing lyrics, as Metrolist does it: every source asked for this song at once, each one's
 * results under its name with how they're timed and how they open. The title and artist are
 * the ones the lookup used, ready to correct (a music video's "artist" is its uploader).
 */
@Composable
fun LyricsSearch(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val c = Glow.colors
    val pvm = rememberPlayerViewModel()
    val ui by pvm.uiState.collectAsStateWithLifecycle()
    val song = ui.currentSong ?: run {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val songArtist = song.artists.joinToString { it.name }
    var title by remember { mutableStateOf(ui.lyricsQueryTitle ?: song.title) }
    var artist by remember { mutableStateOf(ui.lyricsQueryArtist ?: songArtist) }
    fun search() {
        val t = title.trim().ifEmpty { song.title }
        val a = artist.trim()
        pvm.loadLyricsProviderResults(
            songId = song.id,
            title = t,
            artist = a,
            duration = song.duration,
            album = song.album,
            isCustomQuery = LyricsUtils.isCustomLyricsQuery(t, a, song.title, songArtist),
        )
    }
    LaunchedEffect(song.id) { search() }
    DisposableEffect(Unit) { onDispose { pvm.uiState.value.lyricsProviderSearch?.cancel() } }
    val search = ui.lyricsProviderSearch
    val groups by (search?.groups ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<LyricsProviderGroup>()) }).collectAsState()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(c.base).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(Icons.Rounded.Close, "Close", onClick = onDismiss)
                Text("Choose lyrics", style = GlowType.titleSmall, color = c.text, modifier = Modifier.weight(1f))
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                GlowTextField(title, { title = it }, label = "Song title")
                Spacer(Modifier.height(10.dp))
                GlowTextField(artist, { artist = it }, label = "Artist")
                Spacer(Modifier.height(12.dp))
                PillButton("Search again", Modifier.fillMaxWidth(), primary = false, height = 44.dp, enabled = title.isNotBlank()) { search() }
            }
            Spacer(Modifier.height(8.dp))
            val shown = groups.filter { it.loading || it.hasResults }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                items(shown, key = { it.provider.name }) { group ->
                    ProviderGroup(group, currentProvider = ui.lyricsProvider, onToggle = { search?.toggle(group.provider) }) { result ->
                        search?.select(result) { chosen ->
                            pvm.selectLyricsProviderResult(song.id, chosen)
                            g.notify("Using lyrics from ${chosen.providerName}")
                            onDismiss()
                        }
                    }
                }
                if (groups.isNotEmpty() && groups.none { it.loading } && groups.none { it.hasResults }) {
                    item {
                        Text(
                            "Nothing found. Try the artist's name as it's credited, or a shorter title.",
                            style = GlowType.secondary,
                            color = c.textSecondary,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderGroup(
    group: LyricsProviderGroup,
    currentProvider: String?,
    onToggle: () -> Unit,
    onSelect: (LyricsProviderResult) -> Unit,
) {
    val c = Glow.colors
    val name = providerName(group.provider)
    val results = group.results.orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.glass)
            .animateContentSize(),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = results.size > 1, onClick = onToggle).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(name, style = GlowType.body.copy(fontWeight = FontWeight.SemiBold), color = c.text)
                Text(
                    when {
                        group.loading -> "Searching…"
                        results.size == 1 -> timingLabel(results.first().timingKind)
                        else -> "${results.size} versions"
                    },
                    style = GlowType.secondary,
                    color = c.textSecondary,
                )
            }
            when {
                group.loading -> CircularProgressIndicator(Modifier.size(16.dp), color = c.textSecondary, strokeWidth = 2.dp)
                currentProvider == name || currentProvider == results.firstOrNull()?.providerName ->
                    Box(Modifier.clip(CircleShape).background(c.text).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("Showing", style = GlowType.caption, color = c.base)
                    }
                results.size > 1 -> Icon(if (group.expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = c.textSecondary)
            }
        }
        val visible = if (group.expanded) results else results.take(1)
        visible.forEach { result -> ResultPreview(result, showKind = results.size > 1) { onSelect(result) } }
    }
}

@Composable
private fun ResultPreview(result: LyricsProviderResult, showKind: Boolean, onClick: () -> Unit) {
    val c = Glow.colors
    // Just the words: the timestamps say nothing a person choosing lyrics needs.
    val preview = result.preview.ifBlank { result.lyrics }.lineSequence()
        .map { it.replace(LRC_STAMP, "").trim() }
        .filter { it.isNotEmpty() && !it.startsWith("[") && !it.startsWith("{") }
        .take(3)
        .joinToString("\n")
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
    ) {
        if (showKind) Text(timingLabel(result.timingKind), style = GlowType.caption, color = c.textSecondary)
        Text(preview, style = GlowType.secondary, color = c.text.copy(alpha = 0.85f), maxLines = 3)
        Text("Use these", style = GlowType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun providerName(provider: LyricsProvider): String = when (provider) {
    LyricsProvider.USER -> stringResource(Res.string.lyrics_provider_user)
    LyricsProvider.LYPRIO -> stringResource(Res.string.brand_lyprio)
    LyricsProvider.BETTERLYRICS -> stringResource(Res.string.brand_better_lyrics)
    LyricsProvider.LRCRED -> stringResource(Res.string.brand_lrcred)
    LyricsProvider.UNISON -> stringResource(Res.string.brand_unison)
    LyricsProvider.LRCLIB -> stringResource(Res.string.brand_lrclib)
    LyricsProvider.KUGOU -> stringResource(Res.string.brand_kugou)
    LyricsProvider.PAXSENIX -> stringResource(Res.string.brand_paxsenix)
    LyricsProvider.YOUTUBESUBTITLE -> stringResource(Res.string.lyrics_youtube_captions)
    LyricsProvider.YOUTUBE -> stringResource(Res.string.youtube_music)
    LyricsProvider.AUTO, LyricsProvider.SIMPMUSIC -> provider.name
}

private fun timingLabel(kind: LyricsTimingKind): String = when (kind) {
    LyricsTimingKind.WORD_SYNCED -> "Word by word"
    LyricsTimingKind.LINE_SYNCED -> "Synced"
    LyricsTimingKind.UNSYNCED -> "Plain text"
}

/**
 * Editing the lyrics as Metrolist keeps them (LRC or its rich format, with translations kept in
 * line), saved for this song the way Metrolist saves your own lyrics.
 */
@Composable
fun LyricsEditor(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val c = Glow.colors
    val pvm = rememberPlayerViewModel()
    val ui by pvm.uiState.collectAsStateWithLifecycle()
    val songId = ui.currentSong?.id
    var text by remember { mutableStateOf(LyricsUtils.lyricsForEditing(ui.rawLyrics, ui.lyrics)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(c.base).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(Icons.Rounded.Close, "Cancel", onClick = onDismiss)
                Column(Modifier.weight(1f)) {
                    Text("Edit lyrics", style = GlowType.titleSmall, color = c.text)
                    Text(ui.currentSong?.title.orEmpty(), style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
                }
                PillButton("Save", height = 40.dp, enabled = songId != null) {
                    songId?.let { pvm.saveCustomLyrics(it, text) }
                    g.notify("Lyrics saved for this song")
                    onDismiss()
                }
            }
            Text(
                "Keep the [mm:ss.xx] stamps to stay in sync. Without them, the lyrics show as plain text.",
                style = GlowType.secondary,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Box(
                Modifier
                    .padding(16.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.glass)
                    .padding(14.dp),
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = GlowType.bodyRegular.copy(color = c.text, fontFamily = FontFamily.Monospace, fontSize = 14.sp, lineHeight = 21.sp),
                    cursorBrush = SolidColor(c.text),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private val LRC_STAMP = Regex("""[\[<]\d+:\d+(?:[.:]\d+)?[\]>]""")

private const val DEFAULT_TEXT_SIZE = 36f
private const val TEXT_SIZE_STEP = 2f
private const val DEFAULT_LINE_SPACING = 1.3f

/** Line spacing a tenth up or down, kept between 1.0× and 2.0×. */
private fun stepSpacing(spacing: Float, direction: Int): Float =
    ((spacing * 10).roundToInt() + direction).coerceIn(10, 20) / 10f

/** A setting with a value and − / + buttons, plus Reset once it has moved off its default. */
@Composable
private fun StepRow(label: String, value: String, changed: Boolean, onReset: () -> Unit, onMinus: () -> Unit, onPlus: () -> Unit) {
    val c = Glow.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = GlowType.body, color = c.text)
            Text(value, style = GlowType.secondary, color = c.textSecondary)
        }
        if (changed) TextAction("Reset", onClick = onReset)
        IconTap(Icons.Rounded.Remove, "Less", size = 40.dp, onClick = onMinus)
        IconTap(Icons.Rounded.Add, "More", size = 40.dp, onClick = onPlus)
    }
}

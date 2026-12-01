/*
 * The lyrics menu, Choose lyrics, the timing sheet and the editor, in Sonder's design. Their
 * options and behaviour follow Metrolist's (https://github.com/metrolistgroup/metrolist, GPL-3.0);
 * the sources answer through its LyricsProviderSearch.
 */
package com.music.bitchord.ui.glow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.music.bitchord.ui.glow.lyrics.TranslationPrefs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The lyrics menu, in Sonder's own sheet: Metrolist's options (edit, refetch, choose another
 * source, translation, romanization, this song's timing, copy) laid out like the song menu.
 */
@Composable
fun LyricsMenuSheet(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    val translate by TranslationPrefs.showTranslation.collectAsStateWithLifecycle()
    val song = g.player.song ?: return
    val metro = com.metrolist.shared.settings.Settings.shared
    val close: (() -> Unit) -> Unit = { action -> onDismiss(); action() }
    val synced = state.entries.any { it.time > 0L }
    GlowSheet(onDismiss, color = playerSheetColor(song.thumbnailUrl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(song.thumbnailUrl, size = 52.dp, shape = RoundedCornerShape(10.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GlowText(song.title, GlowType.titleSmall, maxLines = 1)
                GlowText(
                    when {
                        state.edited -> "Your lyrics"
                        state.entries.isEmpty() -> if (state.isLoading) "Looking for lyrics…" else "No lyrics found"
                        state.provider == com.music.bitchord.ui.glow.lyrics.SonderLyricsSession.LOCAL_FILE -> "From this song's file"
                        else -> "Lyrics from " + (com.metrolist.shared.model.lyricsProviderLabel(state.provider, state.document) ?: state.provider)
                    },
                    GlowType.secondary.copy(fontSize = 14.sp),
                    color = c.textSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile(Icons.Rounded.Edit, if (state.entries.isEmpty()) "Write" else "Edit", Modifier.weight(1f)) {
                close {
                    g.lyricsEditorText = LyricsUtils.lyricsForEditing(state.raw, state.entries)
                    g.lyricsEditorOpen = true
                }
            }
            QuickTile(Icons.Rounded.Refresh, "Refetch", Modifier.weight(1f)) {
                close { vm.lyricsSession.refetch(state.queryTitle, state.queryArtist) }
            }
            QuickTile(Icons.Rounded.Search, "Sources", Modifier.weight(1f)) { close { g.lyricsSearchOpen = true } }
        }
        Spacer(Modifier.height(8.dp))
        MenuToggleRow(Icons.Rounded.Translate, "Translate", translate) { TranslationPrefs.setShowTranslation(it) }
        MenuToggleRow(Icons.Rounded.Language, "Romanize", metro.lyricsRomanizationEnabled) { metro.lyricsRomanizationEnabled = it }
        if (synced) {
            MenuRow(
                Icons.Rounded.Timer,
                "Timing for this song",
                value = when {
                    state.timingOffsetMs == 0 -> "In time"
                    state.timingOffsetMs > 0 -> "+${state.timingOffsetMs} ms"
                    else -> "${state.timingOffsetMs} ms"
                },
            ) { close { g.lyricsOffsetOpen = true } }
        }
        if (state.entries.isNotEmpty()) {
            MenuRow(Icons.Rounded.ContentCopy, "Copy lyrics") {
                close {
                    val clip = g.context.getSystemService(android.content.ClipboardManager::class.java)
                    clip?.setPrimaryClip(android.content.ClipData.newPlainText("lyrics", LyricsUtils.toPlainText(state.entries)))
                    g.notify("Lyrics copied")
                }
            }
        }
        if (state.edited) MenuRow(Icons.Rounded.Restore, "Undo my edit") { close { vm.resetEditedLyrics() } }
        MenuRow(Icons.Rounded.Tune, "Lyrics settings") { close { g.playerOpen = false; g.push(Route.SettingsLyrics) } }
    }
}

/** A menu row with a switch, in the song menu's style. */
@Composable
private fun MenuToggleRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = Glow.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
        GlowSwitch(checked, onChange)
    }
}

/**
 * Metrolist's "Search lyrics" then "Choose lyrics", as one Sonder page: the title and artist the
 * automatic search used (ready to correct), then every source's answers as they land, grouped by
 * source; tapping one uses it for this song from now on.
 */
@Composable
fun LyricsSearch(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf(state.queryTitle ?: g.player.song?.title.orEmpty()) }
    var artist by remember { mutableStateOf(state.queryArtist ?: g.player.song?.artist.orEmpty()) }
    var searched by remember { mutableStateOf(false) }
    val search = state.providerSearch.takeIf { searched }
    val groups by (search?.groups ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) }).collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<com.metrolist.shared.model.LyricsProvider?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.lyricsState.value.providerSearch?.cancel() } }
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
                Spacer(Modifier.height(14.dp))
                val busy = groups.any { it.loading }
                PillButton(if (searched && busy) "Searching…" else "Search every source", Modifier.fillMaxWidth(), height = 46.dp, enabled = title.isNotBlank()) {
                    vm.lyricsSession.loadProviders(title.trim(), artist.trim())
                    searched = true
                    expanded = null
                }
            }
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                val shown = groups.filter { it.hasResults }
                if (searched && shown.isEmpty() && groups.none { it.loading }) {
                    item {
                        Text(
                            "Nothing found. Try the artist's name as it's credited, or a shorter title.",
                            style = GlowType.secondary,
                            color = c.textSecondary,
                            modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                shown.forEach { group ->
                    val results = group.results.orEmpty()
                    val open = expanded == group.provider || results.size == 1
                    item(key = group.provider.name) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = results.size > 1) { expanded = if (expanded == group.provider) null else group.provider }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(group.provider.label(), style = GlowType.body, color = c.text, modifier = Modifier.weight(1f))
                            if (results.size > 1) Text("${results.size} versions", style = GlowType.secondary, color = c.textSecondary)
                        }
                    }
                    if (open) {
                        items(results.size, key = { "${group.provider.name}-$it" }) { i ->
                            val result = results[i]
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(c.glass)
                                    .clickable {
                                        search?.select(result) { picked ->
                                            vm.lyricsSession.select(picked)
                                            g.notify("Using lyrics from ${picked.providerName}")
                                            onDismiss()
                                        }
                                    }
                                    .padding(14.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(result.providerName, style = GlowType.body, color = c.text, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(
                                        when (result.timingKind) {
                                            com.metrolist.shared.model.LyricsTimingKind.WORD_SYNCED -> "Word by word"
                                            com.metrolist.shared.model.LyricsTimingKind.LINE_SYNCED -> "Synced"
                                            com.metrolist.shared.model.LyricsTimingKind.UNSYNCED -> "Plain text"
                                        },
                                        style = GlowType.secondary,
                                        color = c.textSecondary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    result.preview.lines().map { it.substringAfter("] ").trim() }.filter { it.isNotEmpty() }.take(3).joinToString("\n"),
                                    style = GlowType.secondary,
                                    color = c.textSecondary,
                                    maxLines = 3,
                                )
                            }
                        }
                    }
                }
                if (searched && groups.any { it.loading }) {
                    item {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = c.textSecondary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "Asking " + groups.filter { it.loading }.joinToString(", ") { it.provider.label() } + "…",
                                style = GlowType.secondary,
                                color = c.textSecondary,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** This song's lyrics earlier or later, in Sonder's sheet: Metrolist's 50 ms steps and ±slider. */
@Composable
fun LyricsOffsetSheet(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    val offset = state.timingOffsetMs
    GlowSheet(onDismiss, color = playerSheetColor(g.player.song?.thumbnailUrl)) {
        Text("Timing for this song", style = GlowType.title, color = c.text)
        Text(
            when {
                offset == 0 -> "In time"
                offset > 0 -> "Lyrics ${offset} ms earlier"
                else -> "Lyrics ${-offset} ms later"
            },
            style = GlowType.secondary,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.Rounded.Remove, "50 ms later") { vm.lyricsSession.setTimingOffset((offset - 50).coerceAtLeast(-OFFSET_LIMIT)) }
            GlowSlider(
                value = offset.toFloat(),
                onValueChange = { vm.lyricsSession.setTimingOffset(((it / 50).roundToInt() * 50)) },
                valueRange = -OFFSET_LIMIT.toFloat()..OFFSET_LIMIT.toFloat(),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            IconTap(Icons.Rounded.Add, "50 ms earlier") { vm.lyricsSession.setTimingOffset((offset + 50).coerceAtMost(OFFSET_LIMIT)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Reset", Modifier.weight(1f), primary = false, height = 46.dp, enabled = offset != 0) { vm.lyricsSession.setTimingOffset(0) }
            PillButton("Done", Modifier.weight(1f), height = 46.dp) { onDismiss() }
        }
    }
}

private const val OFFSET_LIMIT = 5_000

/**
 * A plain editor over the lyrics as Metrolist prepares them for editing: word stamps kept when
 * the source had them, line stamps otherwise, so a fix to one word doesn't throw the timing away.
 */
@Composable
fun LyricsEditor(initial: String, onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val edited by vm.lyricsEdited.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(c.base).statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(Icons.Rounded.Close, "Cancel", onClick = onDismiss)
                Column(Modifier.weight(1f)) {
                    Text("Edit lyrics", style = GlowType.titleSmall, color = c.text)
                    Text(g.player.song?.title.orEmpty(), style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
                }
                if (edited) {
                    IconTap(Icons.Rounded.Restore, "Undo my edit") {
                        vm.resetEditedLyrics()
                        g.notify("Your edit was removed")
                        onDismiss()
                    }
                }
                PillButton("Save", height = 40.dp) {
                    vm.saveEditedLyrics(text)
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
            Spacer(Modifier.height(4.dp))
        }
    }
}

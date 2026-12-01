/*
 * The lyrics menu, editor and timing dialog. The menu, "Choose lyrics", the search and the
 * offset editor are Metrolist's own (https://github.com/metrolistgroup/metrolist, GPL-3.0),
 * drawn in Sonder's colours; this file feeds them the playing song.
 */
package com.music.bitchord.ui.glow

import androidx.compose.foundation.background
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
import com.metrolist.shared.ui.components.lyrics.LyricsOffsetEditor
import com.metrolist.shared.ui.menu.LyricsMenu
import com.metrolist.shared.ui.menu.LyricsMenuSong
import com.metrolist.shared.viewmodels.LyricsUiState
import com.music.bitchord.ui.glow.lyrics.MetrolistTheme

/** Metrolist's lyrics menu for the playing song. */
@Composable
fun LyricsMenuSheet(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    val song = g.player.song ?: return
    val sheet = playerSheetColor(song.thumbnailUrl)
    MetrolistTheme(surface = sheet) {
        LyricsMenu(
            song = LyricsMenuSong(song.videoId, song.title, song.artist, song.thumbnailUrl),
            lyricsUiState = LyricsUiState(
                songId = state.videoId,
                lyrics = state.entries,
                rawLyrics = state.raw,
                songwriters = state.document?.song?.songwriters.orEmpty(),
                agents = state.document?.agents.orEmpty(),
                provider = state.provider,
                queryTitle = state.queryTitle,
                queryArtist = state.queryArtist,
                timingOffsetMs = state.timingOffsetMs,
                isLoading = state.isLoading,
                providerSearch = state.providerSearch,
            ),
            onDismiss = onDismiss,
            onEdit = { raw ->
                g.lyricsEditorText = raw
                g.lyricsEditorOpen = true
            },
            sheetColor = sheet,
            onRefetch = { title, artist -> vm.lyricsSession.refetch(title, artist) },
            onLoadProviders = { title, artist -> vm.lyricsSession.loadProviders(title, artist) },
            onSelectProvider = { result ->
                vm.lyricsSession.select(result)
                g.notify("Using lyrics from ${result.providerName}")
            },
            onShowLyricsOffset = { g.lyricsOffsetOpen = true },
            onLyricsChanged = {},
            onCopied = { g.notify("Lyrics copied") },
        )
    }
}

/** Metrolist's offset editor in a sheet: this song's lyrics earlier or later, in ms. */
@Composable
fun LyricsOffsetSheet(onDismiss: () -> Unit) {
    val g = LocalGlow.current
    val vm = g.vm
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    val sheet = playerSheetColor(g.player.song?.thumbnailUrl)
    GlowSheet(onDismiss, color = sheet) {
        MetrolistTheme(surface = sheet) {
            LyricsOffsetEditor(
                offsetMs = state.timingOffsetMs,
                onOffsetChange = vm.lyricsSession::setTimingOffset,
                onDone = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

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

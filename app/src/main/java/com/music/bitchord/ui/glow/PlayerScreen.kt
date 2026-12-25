package com.music.bitchord.ui.glow

import com.music.bitchord.data.model.durationMillis
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.music.bitchord.playback.contextEntryKey
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.toggleAutoplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PlayerScreen() {
    val g = LocalGlow.current
    val player = g.player
    val song = player.song ?: return
    val c = Glow.colors
    val hideStatus by GlowPrefs.hideStatusBarInPlayer.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(hideStatus, view) {
        val window = (view.context as? android.app.Activity)?.window
        val insets = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        if (hideStatus) {
            insets?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets?.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
        onDispose { if (hideStatus) insets?.show(androidx.core.view.WindowInsetsCompat.Type.statusBars()) }
    }

    Box(
        Modifier
            .fillMaxSize()
            // Neutral under the background, not the app's blue-tinted base: below full glow
            // strength it shows through, and tinted every cover's colours towards blue.
            .background(if (c.isDark) Color.Black else Color.White)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        PlayerBackdrop(song)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= 840.dp && maxWidth > maxHeight) {
                WidePlayer(song)
            } else if (maxWidth > maxHeight && maxWidth > 600.dp) {
                LandscapePlayer(song)
            } else {
                PortraitPlayer(song)
            }
        }
    }
}

/**
 * Cross-fades the player's panes (cover, lyrics, queue) without clipping them.
 *
 * Not AnimatedContent: for the length of a switch it wraps each pane in a layer
 * that clips to the pane's bounds, and the cover is exactly as wide as the
 * pane, so its side shadows were cut off until the switch ended. Here each pane
 * fades by modulating the alpha of what it draws, in no clipped or offscreen
 * layer, so the shadow is drawn whole throughout.
 */
private val PANE_MARGIN = 20.dp

/**
 * The size the playing song's cover is fetched at, everywhere it is shown (player, mini
 * player, lyrics header), so all of them share one downloaded image.
 */
internal const val PLAYER_ART_PX = 1080

@Composable
private fun PaneSwitcher(
    pane: PlayerPane,
    modifier: Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.(PlayerPane) -> Unit,
) {
    // The panes on screen and how opaque each is. Driven by plain animations that always end
    // by dropping the panes switched away from: built on updateTransition, the pane being left
    // sometimes never finished leaving and stayed drawn over the new one.
    var shown by remember { mutableStateOf(listOf(pane)) }
    val alphas = remember { mutableMapOf(pane to androidx.compose.animation.core.Animatable(1f)) }
    LaunchedEffect(pane) {
        if (pane !in shown) shown = shown + pane
        val incoming = alphas.getOrPut(pane) { androidx.compose.animation.core.Animatable(0f) }
        kotlinx.coroutines.coroutineScope {
            launch { incoming.animateTo(1f, tween(200)) }
            for (other in shown) {
                if (other != pane) alphas[other]?.let { launch { it.animateTo(0f, tween(150)) } }
            }
        }
        shown = listOf(pane)
        alphas.keys.retainAll(setOf(pane))
    }
    // A fading layer is clipped to its own bounds while it fades. The player's 20dp side
    // margin is therefore moved inside each pane's layer, so the layer reaches the screen
    // edges and the cover's side shadows have room to be drawn mid-switch.
    Box(
        modifier.layout { measurable, constraints ->
            val margin = PANE_MARGIN.roundToPx()
            val wide = constraints.copy(
                minWidth = constraints.minWidth + 2 * margin,
                maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * margin else constraints.maxWidth,
            )
            val placeable = measurable.measure(wide)
            layout((placeable.width - 2 * margin).coerceIn(constraints.minWidth, constraints.maxWidth), placeable.height) { placeable.place(-margin, 0) }
        },
    ) {
        // The pane switched to is drawn last, so it is on top and takes the touches.
        shown.sortedBy { it == pane }.forEach { each ->
            androidx.compose.runtime.key(each) {
                val alpha = alphas[each]
                Column(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            this.alpha = alpha?.value ?: 1f
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                        }
                        .padding(horizontal = PANE_MARGIN),
                ) { content(each) }
            }
        }
    }
}

/**
 * Behind the player: the cover itself, turned, twisted and blurred into a
 * liquid (see [LiquidArtwork]), a mesh of a fixed colour when the glow isn't
 * taken from the artwork, or the still glow when that's turned off.
 */
@Composable
internal fun PlayerBackdrop(song: Song) {
    val c = Glow.colors
    val liquid by GlowPrefs.liquidBackground.collectAsStateWithLifecycle()
    val fromArtwork by GlowPrefs.glowFromArtwork.collectAsStateWithLifecycle()
    val fixed by GlowPrefs.fixedColor.collectAsStateWithLifecycle()
    val intensity by GlowPrefs.glowIntensity.collectAsStateWithLifecycle()
    val reduce = rememberReduceMotion()
    val animated by com.music.bitchord.data.PerformanceProfile.animatedBackground.collectAsStateWithLifecycle()
    if (!liquid || !animated) {
        CoverGlow(song.thumbnailUrl, height = 900.dp, intensity = 0.55f)
        return
    }
    val cover = rememberGlowPalette(song.thumbnailUrl.takeIf { fromArtwork })
    val palette = when {
        !fromArtwork -> Color(fixed).let { f -> CoverPalette(listOf(f, lerp(f, Color.White, 0.25f)), listOf(0.8f, 0.2f)) }
        // Until the cover's colours are known: the last cover's, or a neutral, never the
        // app's own blue-tinted base.
        else -> cover ?: ArtworkPalettes.last ?: CoverPalette(listOf(if (c.isDark) Color(0xFF121212) else Color(0xFFEDEDED)), listOf(1f))
    }
    // Opaque at the default strength, so the colours on screen are the cover's.
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = intensity.coerceIn(0.3f, 1f) }) {
        if (fromArtwork) {
            LiquidArtwork(song.thumbnailUrl, palette, moving = !reduce, dark = c.isDark)
        } else {
            GlowMesh(palette, moving = !reduce, dark = c.isDark)
        }
    }
    // Only enough shade to keep the controls readable, mostly at the bottom where they are.
    // Neutral black (white in light mode): the app's base colour is a dark blue-teal, and at
    // up to 70% it turned the lower half of every cover's colours blue. On If You're Reading
    // This It's Too Late (white and black) the bottom came out (65, 73, 74) instead of grey.
    val shade = if (c.isDark) Color.Black else Color.White
    Box(
        Modifier.fillMaxSize().background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to shade.copy(alpha = 0.12f),
                0.55f to shade.copy(alpha = 0.18f),
                1f to shade.copy(alpha = if (c.isDark) 0.7f else 0.75f),
            ),
        ),
    )
}

@Composable
private fun PortraitPlayer(song: Song) {
    val g = LocalGlow.current
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        PlayerHeader(song)
        PaneSwitcher(g.playerPane, Modifier.weight(1f)) { pane ->
            when (pane) {
                PlayerPane.NOW_PLAYING -> {
                    // Laid out like the reference: cover, title, seek bar and controls sit
                    // together at set gaps above the bottom bar; spare height goes above the cover.
                    Spacer(Modifier.weight(1f))
                    Artwork(song, Modifier.fillMaxWidth().aspectRatio(1f))
                    Spacer(Modifier.height(30.dp))
                    TitleRow(song, large = true)
                }
                PlayerPane.LYRICS -> {
                    LyricsPane(Modifier.weight(1f))
                    Spacer(Modifier.height(12.dp))
                    TitleRow(song, large = false)
                }
                PlayerPane.QUEUE -> QueuePane(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(26.dp))
        SeekBar()
        Spacer(Modifier.height(25.dp))
        Controls()
        Spacer(Modifier.height(32.dp))
        PaneBar()
        // As in the reference, the bar sits about 50dp off the bottom edge, counting the
        // system's navigation area, so the cover and controls keep their places with it.
        val navInset = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
        Spacer(Modifier.height((50.dp - navInset).coerceAtLeast(12.dp)))
    }
}

@Composable
private fun LandscapePlayer(song: Song) {
    val g = LocalGlow.current
    Row(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        // The cover gets at most ~45% of the width, so on a wide, short screen (a TV is 960×540dp)
        // the controls keep enough room; a full-height square left them squashed into a sliver.
        Box(Modifier.weight(0.85f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Artwork(song, Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true))
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            PlayerHeader(song, lyricsMenu = true)
            when (g.playerPane) {
                PlayerPane.NOW_PLAYING -> {
                    Spacer(Modifier.weight(1f))
                    TitleRow(song, large = true)
                    Spacer(Modifier.weight(1f))
                }
                PlayerPane.LYRICS -> LyricsPane(Modifier.weight(1f))
                PlayerPane.QUEUE -> QueuePane(Modifier.weight(1f))
            }
            SeekBar()
            Spacer(Modifier.height(12.dp))
            Controls()
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 320.dp)) { PaneBar() }
            }
        }
    }
}

/**
 * TV and tablet (wide screens): a rail on the left (Home, Search, Library), the player, and
 * Lyrics / Up next / Devices tabs at the top right. With no tab selected the player sits in
 * the middle of the screen; picking Lyrics or Up next slides it left and opens that pane
 * beside it. Choosing the selected tab again closes the pane.
 */
@Composable
private fun WidePlayer(song: Song) {
    val g = LocalGlow.current
    val c = Glow.colors
    val lyricsState by g.vm.lyricsState.collectAsStateWithLifecycle()
    // Opens on the lyrics tab; choosing Lyrics again closes it and centres the player.
    LaunchedEffect(Unit) { if (g.playerPane == PlayerPane.NOW_PLAYING) g.playerPane = PlayerPane.LYRICS }
    val paneOpen = g.playerPane != PlayerPane.NOW_PLAYING
    Row(Modifier.fillMaxSize()) {
        PlayerRail()
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 36.dp, vertical = 24.dp),
        ) {
            // The column is as wide as the cover, and the cover as tall as the screen leaves
            // after the header, title, seek bar and controls (~236dp), so every part lines up
            // under the cover. A 960×540dp TV gets a ~256dp cover.
            val playerWidth = (maxHeight - 236.dp).coerceIn(220.dp, minOf(maxWidth * 0.45f, 460.dp))
            val tabsLeft = maxWidth - 376.dp
            val columnRight = (maxWidth + playerWidth) / 2
            val clearOfTabs = if (paneOpen) 0.dp else (columnRight - tabsLeft).coerceAtLeast(0.dp)
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = if (paneOpen) Arrangement.spacedBy(48.dp) else Arrangement.Center,
            ) {
                Column(Modifier.width(playerWidth).fillMaxHeight()) {
                    // Centred, the column's top runs under the tabs at the top right: keep the
                    // header (and its close arrow) clear of them.
                    Row(Modifier.height(44.dp).padding(end = clearOfTabs), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Listening to", style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
                            Text(
                                song.radioName ?: song.playbackSource ?: song.albumName ?: "Your queue",
                                style = GlowType.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                                color = c.text,
                                maxLines = 1,
                            )
                        }
                        // For touch screens; the remote's Back does the same.
                        IconTap(Icons.Rounded.KeyboardArrowDown, "Close player", iconSize = 28.dp) { g.playerOpen = false }
                    }
                    Spacer(Modifier.weight(1f))
                    Artwork(song, Modifier.fillMaxWidth().aspectRatio(1f))
                    Spacer(Modifier.height(14.dp))
                    TitleRow(song, large = false, lyricsMenuFromMore = false, showCover = false)
                    Spacer(Modifier.height(8.dp))
                    SeekBar()
                    Spacer(Modifier.height(4.dp))
                    Controls(compact = true)
                    Spacer(Modifier.weight(1f))
                }
                // Shown or not, no slide: an animated exit was left half-way on the TV (the
                // lyrics' frame loop kept it from finishing), so the pane stayed on screen over
                // the player and the player never moved to the middle.
                if (paneOpen) {
                    Column(Modifier.weight(1f).fillMaxHeight().padding(top = 64.dp)) {
                        if (g.playerPane == PlayerPane.QUEUE) QueuePane(Modifier.weight(1f)) else LyricsPane(Modifier.weight(1f))
                    }
                }
            }
            // The tabs stay in one place whether or not a pane is open, so the remote finds them.
            Row(
                Modifier.align(Alignment.TopEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (g.playerPane == PlayerPane.LYRICS && lyricsState.entries.isNotEmpty()) {
                    val translating = com.metrolist.shared.settings.Settings.shared.lyricsShowTranslations
                    IconTap(
                        Icons.Rounded.Translate,
                        if (translating) "Hide translation" else "Translate lyrics",
                        tint = if (translating) c.text else c.textSecondary,
                        iconSize = 22.dp,
                    ) { com.music.bitchord.ui.glow.lyrics.toggleLyricsTranslations() }
                }
                if (g.playerPane == PlayerPane.LYRICS) {
                    // The lyrics menu: source, timing, translation, search.
                    IconTap(Icons.Rounded.MoreHoriz, "Lyrics options", iconSize = 24.dp) { g.lyricsMenuOpen = true }
                }
                Segmented(
                    listOf("Lyrics", "Up next", "Devices"),
                    when (g.playerPane) {
                        PlayerPane.LYRICS -> 0
                        PlayerPane.QUEUE -> 1
                        PlayerPane.NOW_PLAYING -> -1
                    },
                    Modifier.width(360.dp),
                ) { i ->
                    when (i) {
                        0 -> g.playerPane = if (g.playerPane == PlayerPane.LYRICS) PlayerPane.NOW_PLAYING else PlayerPane.LYRICS
                        1 -> g.playerPane = if (g.playerPane == PlayerPane.QUEUE) PlayerPane.NOW_PLAYING else PlayerPane.QUEUE
                        else -> g.devicesOpen = true
                    }
                }
            }
        }
    }
}

/** The app's rail, inside the wide player: a tab closes the player and goes there. */
@Composable
private fun PlayerRail() {
    val g = LocalGlow.current
    val c = Glow.colors
    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier
                .fillMaxHeight()
                .width(84.dp)
                .statusBarsPadding()
                .padding(top = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            listOf(
                Triple("Home", Icons.Rounded.Home, 0),
                Triple("Search", Icons.Rounded.Search, 1),
                Triple("Library", Icons.AutoMirrored.Rounded.FormatListBulleted, 2),
            ).forEach { (label, icon, tab) ->
                Column(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { g.playerOpen = false; g.selectTab(tab) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(label, style = GlowType.caption.copy(fontSize = 12.sp), color = c.textSecondary)
                }
            }
        }
        Box(Modifier.fillMaxHeight().width(1.dp).background(c.divider))
    }
}

@Composable
private fun PlayerHeader(song: Song, lyricsMenu: Boolean = false) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val lyricsState by vm.lyricsState.collectAsStateWithLifecycle()
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .pullToClose(g),
    ) {
        IconTap(Icons.Rounded.KeyboardArrowDown, "Close player", iconSize = 32.dp, modifier = Modifier.align(Alignment.CenterStart).offset(x = (-10).dp)) {
            g.playerOpen = false
        }
        Column(Modifier.align(Alignment.Center).padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val (top, bottom) = when (g.playerPane) {
                PlayerPane.LYRICS -> "Lyrics" to (
                    when {
                        lyricsState.entries.isNotEmpty() -> com.metrolist.shared.model.lyricsProviderLabel(lyricsState.provider, lyricsState.document)
                            ?.takeUnless { it == com.music.bitchord.ui.glow.lyrics.SonderLyricsSession.LOCAL_FILE }
                            ?.let { if (it == "User") "Your lyrics" else it } ?: "From this song's file"
                        lyricsState.checked -> "No lyrics found"
                        else -> "Looking for lyrics…"
                    }
                    )
                PlayerPane.QUEUE -> "" to "Up next"
                PlayerPane.NOW_PLAYING -> "Listening to" to (song.radioName ?: song.playbackSource ?: song.albumName ?: "Your queue")
            }
            if (top.isNotEmpty()) Text(top, style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (g.playerPane == PlayerPane.NOW_PLAYING) {
                    Icon(Icons.Rounded.MusicNote, null, tint = c.text, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(bottom, style = GlowType.body.copy(fontWeight = FontWeight.SemiBold, fontSize = if (g.playerPane == PlayerPane.QUEUE) 18.sp else 16.sp), color = c.text, maxLines = 1)
            }
        }
        if (g.playerPane == PlayerPane.QUEUE) {
            TextAction("Clear", Modifier.align(Alignment.CenterEnd)) { g.actions.clearUpcoming() }
        }
        if (lyricsMenu && g.playerPane == PlayerPane.LYRICS) {
            // Landscape has no title row on the lyrics pane, so its ⋯ (the lyrics menu) is here.
            IconTap(Icons.Rounded.MoreHoriz, "Lyrics options", iconSize = 24.dp, modifier = Modifier.align(Alignment.CenterEnd)) {
                g.lyricsMenuOpen = true
            }
        }
        if (g.playerPane == PlayerPane.LYRICS && lyricsState.entries.isNotEmpty()) {
            val translating = com.metrolist.shared.settings.Settings.shared.lyricsShowTranslations
            val tint by animateColorAsState(if (translating) c.onPrimary else c.text, label = "translateTint")
            val bg by animateColorAsState(if (translating) c.primary else Color.Transparent, label = "translateBg")
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = if (lyricsMenu) 44.dp else 0.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { com.music.bitchord.ui.glow.lyrics.toggleLyricsTranslations() }
                    .semantics { contentDescription = if (translating) "Hide translation" else "Translate lyrics" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Translate, null, tint = tint, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * Drags anywhere it's applied pull the whole player down with the finger;
 * letting go far enough (or with a flick) closes it, otherwise it springs back.
 */
private fun Modifier.pullToClose(g: GlowState): Modifier = pointerInput(Unit) {
    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
    val screen = (g.context.resources.displayMetrics.heightPixels).toFloat()
    detectVerticalDragGestures(
        onDragStart = { tracker.resetTracking() },
        onDragEnd = { g.releasePlayerDrag(screen, tracker.calculateVelocity().y) },
        onDragCancel = { g.releasePlayerDrag(screen) },
    ) { change, dy ->
        change.consume()
        g.playerDrag = (g.playerDrag + dy).coerceAtLeast(0f)
        // The player moves with the finger, so track the drag itself, not the pointer's local position.
        tracker.addPosition(change.uptimeMillis, androidx.compose.ui.geometry.Offset(0f, g.playerDrag))
    }
}

/** The cover, or the "can't play" card in its place, with swipe-to-skip. */
@Composable
private fun Artwork(song: Song, modifier: Modifier) {
    val g = LocalGlow.current
    val c = Glow.colors
    var dragX by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(dragX, label = "swipe")
    val shadow by animateFloatAsState(if (g.player.isPlaying) 1f else 0.4f, tween(500), label = "artShadow")
    Box(
        modifier
            .graphicsLayer {
                translationX = offset * 0.35f
                rotationZ = offset * 0.004f
            }
            .coverShadow(12.dp, weight = 0.55f + 0.45f * shadow)
            .pullToClose(g)
            .clip(RoundedCornerShape(12.dp))
            .background(c.glassStrong)
            .pointerInput(song.videoId) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val controller = g.controller
                        when {
                            dragX < -160f -> controller?.seekToNext()
                            dragX > 160f -> controller?.seekToPrevious()
                        }
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                ) { _, delta -> dragX += delta }
            },
    ) {
        AnimatedContent(
            targetState = song.thumbnailUrl,
            transitionSpec = {
                (fadeIn(tween(420)) + androidx.compose.animation.scaleIn(tween(420), initialScale = 1.06f)) togetherWith fadeOut(tween(300))
            },
            label = "art",
        ) { url ->
            ArtImage(url, PLAYER_ART_PX, Modifier.fillMaxSize(), contentDescription = song.title)
        }
        val error = g.player.error
        if (error != null) PlaybackErrorCard(error)
    }
}

@Composable
private fun PlaybackErrorCard(error: String) {
    val g = LocalGlow.current
    val c = Glow.colors
    var countdown by remember(error) { mutableIntStateOf(5) }
    LaunchedEffect(error) {
        while (countdown > 0) {
            delay(1000)
            countdown--
        }
        if (g.player.hasNext) g.controller?.seekToNext()
    }
    Column(
        Modifier.fillMaxSize().background(Color(0xE6201717)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.danger.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = c.danger, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("This song can't play right now", style = GlowType.titleSmall.copy(fontSize = 19.sp), color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "It may be unavailable where you are, or the connection dropped.",
            style = GlowType.bodyRegular,
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Try again", height = 42.dp) {
                g.controller?.let { it.prepare(); it.play() }
            }
            PillButton("Skip", primary = false, height = 42.dp, enabled = g.player.hasNext) { g.controller?.seekToNext() }
        }
        if (g.player.hasNext && countdown > 0) {
            Spacer(Modifier.height(12.dp))
            Text("Skipping to the next song in $countdown s", style = GlowType.secondary, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun TitleRow(song: Song, large: Boolean, lyricsMenuFromMore: Boolean = true, showCover: Boolean = true) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val likes by vm.likeStatuses.collectAsStateWithLifecycle()
    val signedIn by vm.signedIn.collectAsStateWithLifecycle()
    val liked = likes[song.videoId] == LikeStatus.LIKE
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!large && showCover) {
            Cover(song.thumbnailUrl, size = 52.dp, shape = RoundedCornerShape(8.dp), px = PLAYER_ART_PX)
            Spacer(Modifier.width(14.dp))
        }
        AnimatedContent(
            targetState = song,
            transitionSpec = {
                (fadeIn(tween(320, 80)) + slideInVertically(tween(320, 80)) { it / 3 }) togetherWith fadeOut(tween(160))
            },
            contentKey = { it.videoId },
            modifier = Modifier.weight(1f),
            label = "title",
        ) { song ->
        Column(Modifier.fillMaxWidth()) {
            Text(
                song.title,
                style = if (large) GlowType.playerTitle else GlowType.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                color = c.text,
                maxLines = 1,
                // Scrolls a few times when it doesn't fit; starts again whenever the player reopens.
                modifier = Modifier
                    .clickable { g.playerOpen = false; g.openAlbumOf(song) }
                    .basicMarquee(iterations = 3, initialDelayMillis = 1500, repeatDelayMillis = 2000),
            )
            // Each credited artist opens their own page.
            ArtistLinks(
                song,
                style = GlowType.bodyRegular.copy(fontSize = if (large) 17.sp else 15.sp),
                color = c.textSecondary,
                before = { g.playerOpen = false },
            )
        }
        }
        if (signedIn) {
            val haptic = rememberHaptic()
            IconTap(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (liked) "Unlike" else "Like",
                iconSize = 24.dp,
                tint = c.text,
                modifier = Modifier.popOnChange(liked, enabled = liked),
            ) {
                haptic()
                g.toggleLike(song)
            }
        }
        IconTap(Icons.Rounded.MoreHoriz, "More options", iconSize = 24.dp) {
            // On the lyrics screen, the menu is about the lyrics (Metrolist's lyrics menu).
            if (lyricsMenuFromMore && g.playerPane == PlayerPane.LYRICS) g.lyricsMenuOpen = true else g.openSongMenu(song, fromPlayer = true)
        }
    }
}

/**
 * The shared playhead as state: a new value every frame while playing, and on every reported
 * position while paused (so a seek still moves the bar).
 */
@Composable
private fun rememberPlayhead(): androidx.compose.runtime.MutableLongState {
    val g = LocalGlow.current
    val state = remember { androidx.compose.runtime.mutableLongStateOf(g.playheadMs()) }
    // Frame by frame only with a real player behind it (screenshot tests hand in a fixed state,
    // and a loop that never ends would keep Compose from ever going idle there).
    val playing = g.player.isPlaying && !g.player.isLoading && g.controller != null
    LaunchedEffect(playing) {
        if (playing) {
            while (true) androidx.compose.runtime.withFrameNanos { state.longValue = g.playheadMs() }
        } else {
            androidx.compose.runtime.snapshotFlow { g.player.position.positionMs to g.player.position.seeks }
                .collect { state.longValue = g.playheadMs() }
        }
    }
    return state
}

@Composable
private fun SeekBar() {
    val g = LocalGlow.current
    val c = Glow.colors
    val player = g.player
    val duration = player.durationMs.coerceAtLeast(0L)
    var dragging by remember { mutableStateOf<Float?>(null) }
    // Moves every frame while playing; read only where it is drawn, so the bar doesn't recompose.
    val playhead = rememberPlayhead()
    val fractionNow = { dragging ?: if (duration > 0) (playhead.longValue.toFloat() / duration).coerceIn(0f, 1f) else 0f }
    val seconds by remember { derivedStateOf { playhead.longValue / 1_000L } }
    val position = seconds * 1_000L
    val density = LocalDensity.current
    Column {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                // Remote: left/right skip back/forward 10 seconds.
                .dpadAdjust(
                    enabled = duration > 0,
                    onDecrease = { g.controller?.let { it.seekTo((it.currentPosition - 10_000L).coerceAtLeast(0L)) } },
                    onIncrease = { g.controller?.let { it.seekTo((it.currentPosition + 10_000L).coerceAtMost(duration)) } },
                )
                // Named for TalkBack and the TV remote, with where the song is.
                .semantics {
                    contentDescription = "Seek"
                    stateDescription = "${position.formatClock()} of ${duration.formatClock()}"
                }
                .pointerInput(duration) {
                    detectTapGestures { offset ->
                        if (duration > 0) g.controller?.seekTo((offset.x / size.width * duration).toLong())
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragging?.let { f -> if (duration > 0) g.controller?.seekTo((f * duration).toLong()) }
                            dragging = null
                        },
                        onDragCancel = { dragging = null },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val width = maxWidth
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.glassStrong))
            Box(
                Modifier.fillMaxWidth().height(4.dp).drawBehind {
                    drawRoundRect(
                        c.text,
                        size = size.copy(width = size.width * fractionNow()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2),
                    )
                },
            )
            val thumb = if (dragging != null) 18.dp else 14.dp
            Box(
                Modifier
                    .offset { IntOffset(with(density) { ((width - thumb) * fractionNow()).roundToPx() }, 0) }
                    .size(thumb)
                    .clip(CircleShape)
                    .background(c.text),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            val shownPos = dragging?.let { (it * duration).toLong() } ?: position
            Text(shownPos.formatClock(), style = GlowType.secondary, color = c.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(
                if (duration > 0) "-" + (duration - shownPos).coerceAtLeast(0).formatClock() else "--:--",
                style = GlowType.secondary,
                color = c.textSecondary,
            )
        }
    }
}

@Composable
private fun Controls(compact: Boolean = false) {
    val g = LocalGlow.current
    val c = Glow.colors
    val player = g.player
    val controller = g.controller
    val shuffle by AppSettings.shuffleEnabled.collectAsStateWithLifecycle()
    val haptic = rememberHaptic()
    // Remote: the player opens with Play/Pause focused, the button wanted most.
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val inputMode = androidx.compose.ui.platform.LocalInputModeManager.current
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(550)
        if (inputMode.inputMode == androidx.compose.ui.input.InputMode.Keyboard) runCatching { playFocus.requestFocus() }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconTap(Icons.Rounded.Shuffle, "Shuffle", tint = if (shuffle) c.text else c.textSecondary, iconSize = 24.dp, modifier = Modifier.popOnChange(shuffle)) { g.toggleShuffle() }
        IconTap(Icons.Rounded.SkipPrevious, "Previous", size = if (compact) 48.dp else 56.dp, iconSize = if (compact) 32.dp else 40.dp) { haptic(); controller?.seekToPrevious() }
        PrimaryCircle(
            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (player.isPlaying) "Pause" else "Play",
            modifier = Modifier.focusRequester(playFocus),
            size = if (compact) 58.dp else 68.dp,
            iconSize = if (compact) 30.dp else 34.dp,
        ) { haptic(); g.actions.togglePlayPause() }
        IconTap(Icons.Rounded.SkipNext, "Next", size = if (compact) 48.dp else 56.dp, iconSize = if (compact) 32.dp else 40.dp, enabled = player.hasNext) { haptic(); controller?.seekToNext() }
        IconTap(
            if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            "Repeat",
            tint = if (player.repeatMode == Player.REPEAT_MODE_OFF) c.textSecondary else c.text,
            iconSize = 24.dp,
            modifier = Modifier.popOnChange(player.repeatMode),
        ) { g.cycleRepeat() }
    }
}

/** Up next · devices · lyrics. The current pane wears the white pill. */
@Composable
private fun PaneBar() {
    val g = LocalGlow.current
    val c = Glow.colors
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(c.glass).padding(4.dp),
    ) {
        PaneButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Up next", g.playerPane == PlayerPane.QUEUE) {
            g.playerPane = if (g.playerPane == PlayerPane.QUEUE) PlayerPane.NOW_PLAYING else PlayerPane.QUEUE
        }
        PaneButton(Icons.Rounded.DevicesOther, "Devices and listening together", false) { g.devicesOpen = true }
        PaneButton(Icons.Rounded.Lyrics, "Lyrics", g.playerPane == PlayerPane.LYRICS) {
            g.playerPane = if (g.playerPane == PlayerPane.LYRICS) PlayerPane.NOW_PLAYING else PlayerPane.LYRICS
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PaneButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = Glow.colors
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) c.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (selected) c.onPrimary else c.text, modifier = Modifier.size(22.dp))
    }
}

// ---- Lyrics ----

@Composable
private fun LyricsPane(modifier: Modifier) {
    val g = LocalGlow.current
    val vm = g.vm
    val c = Glow.colors
    val state by vm.lyricsState.collectAsStateWithLifecycle()
    val keepOn by GlowPrefs.lyricsKeepScreenOn.collectAsStateWithLifecycle()
    val liquid by GlowPrefs.liquidBackground.collectAsStateWithLifecycle()
    val player by rememberUpdatedState(g.player)
    val trackId = g.player.song?.videoId.orEmpty()
    val view = LocalView.current
    DisposableEffect(view, keepOn) {
        val was = view.keepScreenOn
        if (keepOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = was }
    }
    // Metrolist re-translates and re-romanizes the lines already showing when these change.
    val metro = com.metrolist.shared.settings.Settings.shared
    val enrichKey = listOf(
        metro.lyricsAiTranslationEnabled, metro.lyricsAiProvider, metro.lyricsAiModel, metro.lyricsAiTargetLanguage,
        metro.lyricsAiTranslationMode, metro.lyricsAiActivationMode, metro.lyricsAiApiKeys, metro.lyricsAiBaseUrl,
        metro.lyricsDeepLApiKey, metro.lyricsDeepLFormality, metro.lyricsAiSystemPrompt,
        metro.lyricsRomanizationEnabled, metro.lyricsRomanizeLanguages, metro.lyricsRomanizeCyrillicByLine,
    )
    var lastEnrichKey by remember { mutableStateOf(enrichKey) }
    LaunchedEffect(enrichKey) {
        if (enrichKey != lastEnrichKey) {
            lastEnrichKey = enrichKey
            vm.lyricsSession.enrich()
        }
    }
    // Metrolist's translation failure message, as Sonder's toast.
    LaunchedEffect(Unit) {
        vm.lyricsSession.translationFailures.collect { failure ->
            g.notify(com.metrolist.shared.ui.components.lyrics.translationFailureMessage(failure))
        }
    }
    val entries = state.entries
    val playbackSpeed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val castState by com.music.bitchord.playback.cast.CastController.state.collectAsStateWithLifecycle()
    val positionFlow = remember { kotlinx.coroutines.flow.MutableStateFlow(player.position.positionMs) }
    LaunchedEffect(positionFlow) {
        androidx.compose.runtime.snapshotFlow { player.position.positionMs }.collect { positionFlow.value = it }
    }
    // Metrolist's share card for selected lines (image with artwork, colours and layout; or text).
    var shareText by remember(trackId) { mutableStateOf<String?>(null) }
    shareText?.let { text ->
        val song = player.song
        com.music.bitchord.ui.glow.lyrics.MetrolistTheme {
            com.metrolist.shared.ui.components.lyrics.LyricsShareDialog(
                text = text,
                songId = trackId,
                title = song?.title.orEmpty(),
                artist = song?.artist.orEmpty(),
                artworkUrl = song?.thumbnailUrl,
                exportLabel = "Share",
                isLocal = !Regex("[A-Za-z0-9_-]{11}").matches(trackId),
                onExport = { image ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { g.shareImage(image.asAndroidBitmap()) }
                },
                onShareText = { shared -> g.shareUrl(song?.title.orEmpty(), shared) },
                onDismiss = { shareText = null },
            )
        }
    }
    Box(modifier.fillMaxWidth()) {
        com.music.bitchord.ui.glow.lyrics.MetrolistTheme {
            com.metrolist.shared.ui.components.lyrics.LyricsView(
                noLyricsText = "No lyrics for this song",
                translationProgress = state.translationProgress,
                autoScrollText = "Back to the song",
                lyricsProvidedBy = { "Lyrics from $it" },
                lyrics = entries,
                songwriters = state.songwriters,
                lyricsWrittenBy = { names -> "Written by " + names.joinToString(", ") },
                agents = state.document?.agents.orEmpty(),
                provider = com.metrolist.shared.model.lyricsProviderLabel(state.provider, state.document)
                    ?.takeUnless { it == com.music.bitchord.ui.glow.lyrics.SonderLyricsSession.LOCAL_FILE },
                lyricsMeta = state.document?.meta,
                // The player's own position, unsmoothed, as Metrolist feeds it (see livePositionMs).
                positionReader = { g.livePositionMs() },
                // A flow the view reads while drawing, as Metrolist feeds it. Passing the position
                // as a plain value rebuilt the whole lyrics view on every position update (twice a
                // second), which showed as a stutter in the word animation.
                currentPositionFlow = positionFlow,
                // This song's timing (the lyrics menu); the view adds "timing for every song" itself.
                timingOffsetMs = state.timingOffsetMs,
                isPlaying = player.isPlaying,
                playbackSpeed = playbackSpeed,
                onSeek = { ms, _ -> if (!g.actions.refusedByHost()) g.controller?.seekTo(ms) },
                isLoading = state.isLoading && entries.isEmpty(),
                onShareSelection = { text -> shareText = text },
                textColor = c.text,
                songId = trackId,
                isBuffering = player.isLoading,
                // As in Metrolist: a cast receiver's position arrives in coarse updates, which the
                // view interpolates between instead of reading them every frame.
                isCasting = castState.casting,
                isLiquidBackground = liquid,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (state.checked && !state.isLoading && entries.isEmpty()) {
            TextAction("Search lyrics", Modifier.align(Alignment.Center).padding(top = 96.dp)) { g.lyricsMenuOpen = true }
        }
    }
}


// ---- Up next ----

@Composable
private fun QueuePane(modifier: Modifier) {
    val g = LocalGlow.current
    val c = Glow.colors
    val player = g.player
    val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
    val shuffle by AppSettings.shuffleEnabled.collectAsStateWithLifecycle()
    val snapshot by com.music.bitchord.playback.BoundedContextRequests.snapshot.collectAsStateWithLifecycle()
    val queue = player.queue
    val currentIndex = player.queueIndex
    val current = player.song
    val history = queue.withIndex().filter { it.index < currentIndex }
    val upcoming = queue.withIndex().filter { it.index > currentIndex }
    val rowHeightPx = with(LocalDensity.current) { 64.dp.toPx() }
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    // The whole album or playlist being played, not just the part of it loaded into the player:
    // the player holds a window around the current song and tops it up as it goes.
    val context = snapshot?.takeIf { snap ->
        val id = snap.request.source.id
        id != null && (current?.playbackSourceId == id || queue.any { it.playbackSourceId == id })
    }
    val canonical = context?.songs.orEmpty()
    val loadedKeys = remember(queue) { queue.mapTo(HashSet()) { it.contextEntryKey() } }
    val currentCanonical = current?.let { cur -> canonical.indexOfFirst { it.contextEntryKey() == cur.contextEntryKey() } } ?: -1
    val earlierInContext = if (!shuffle && currentCanonical > 0) {
        canonical.subList(0, currentCanonical).withIndex().filter { it.value.contextEntryKey() !in loadedKeys }
    } else {
        emptyList()
    }
    val restOfContext = canonical.withIndex().filter { (i, s) ->
        s.contextEntryKey() !in loadedKeys && (shuffle || i > currentCanonical)
    }
    val playAt: (Int) -> Unit = { i ->
        context?.let { snap -> g.actions.playFrom(snap.songs, i, snap.request.source, boundedContext = true, continuationToken = snap.continuationToken) }
    }
    val listState = rememberLazyListState()
    // On the current song, with what came before it above: when the pane opens, and again
    // whenever the song changes or the queue is rearranged (shuffle reorders it, and the list
    // used to stay at the top for as long as shuffle was on), unless the listener has
    // scrolled it by hand since.
    val before = earlierInContext.size + history.size + (if (earlierInContext.isNotEmpty() || history.isNotEmpty()) 1 else 0)
    var handScrolled by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is androidx.compose.foundation.interaction.DragInteraction.Start) handScrolled = true
        }
    }
    LaunchedEffect(current?.videoId, current?.queueEntryId) { handScrolled = false }
    LaunchedEffect(current?.videoId, current?.queueEntryId, before, shuffle) {
        if (handScrolled) return@LaunchedEffect
        // Wait for the list to hold the current song before jumping to it.
        androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > before }
        if (!handScrolled) listState.scrollToItem(before)
    }

    val sourceTitle = context?.request?.source?.title ?: current?.radioName ?: current?.playbackSource
    val isTv = com.music.bitchord.data.PerformanceProfile.isTv
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Playing from", style = GlowType.secondary, color = c.textSecondary)
                GlowText(sourceTitle ?: "Your queue", GlowType.titleSmall, maxLines = 1)
            }
            Spacer(Modifier.width(12.dp))
            AutoplayPill(autoplay) { g.controller?.toggleAutoplay() }
        }
        LazyColumn(
            Modifier.weight(1f).fadingEdges(top = 12.dp, bottom = 28.dp),
            state = listState,
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        ) {
            if (earlierInContext.isNotEmpty() || history.isNotEmpty()) {
                item(key = "h-earlier") { QueueHeader("Earlier", count = earlierInContext.size + history.size) }
                items(earlierInContext, key = { "ec" + it.index + it.value.videoId }) { (i, song) ->
                    QueueRow(song, dimmed = true, onClick = { playAt(i) })
                }
                items(history, key = { "h" + it.index + (it.value.queueEntryId ?: it.value.videoId) }) { entry ->
                    QueueRow(entry.value, dimmed = true, onClick = { g.actions.skipToQueueIndex(entry.index) }, onRemove = { g.actions.removeQueueItem(entry.index) }, showRemove = isTv)
                }
            }
            if (current != null) {
                item(key = "now") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.glass)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(current.thumbnailUrl, size = 52.dp, shape = RoundedCornerShape(10.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Now playing", style = GlowType.secondary.copy(fontSize = 12.sp), color = c.textSecondary, maxLines = 1)
                            GlowText(current.title, GlowType.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                            GlowText(current.artist, GlowType.secondary, color = c.textSecondary, maxLines = 1)
                        }
                        PlayingBars(Modifier.padding(start = 8.dp, end = 6.dp), playing = player.isPlaying)
                    }
                }
            }
            // Up next, in the groups the player plays them in: what you queued, the rest of what
            // you're playing, then Autoplay's picks.
            var lastTier: com.music.bitchord.data.model.QueueTier? = null
            upcoming.forEachIndexed { position, entry ->
                val song = entry.value
                val tier = song.queueTier
                if (tier != lastTier) {
                    // This run of the same kind, up to where the next kind starts.
                    val group = upcoming.drop(position).takeWhile { it.value.queueTier == tier }.map { it.value }
                    val title = when (tier) {
                        com.music.bitchord.data.model.QueueTier.USER_QUEUE -> "Queued by you"
                        com.music.bitchord.data.model.QueueTier.AUTOPLAY -> "Autoplay"
                        else -> sourceTitle?.let { "Next from $it" } ?: "Next"
                    }
                    item(key = "h-u-${entry.index}") { QueueHeader(title, count = group.size, totalMs = group.sumOf { it.durationMillis() }) }
                    lastTier = tier
                }
                item(key = "u" + (song.queueEntryId ?: song.videoId) + entry.index) {
                    val isDragging = draggingIndex == entry.index
                    Box(
                        Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffset else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDragging) c.glassStrong else Color.Transparent),
                    ) {
                        QueueRow(
                            song,
                            onClick = { g.actions.skipToQueueIndex(entry.index) },
                            onRemove = { g.actions.removeQueueItem(entry.index) },
                            showRemove = isTv,
                            handle = {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        // Remote: focus the handle, then up/down move the song within Up next.
                                        .dpadAdjust(
                                            vertical = true,
                                            onDecrease = { if (entry.index < queue.lastIndex) g.actions.moveQueueItem(entry.index, entry.index + 1) },
                                            onIncrease = { if (entry.index > currentIndex + 1) g.actions.moveQueueItem(entry.index, entry.index - 1) },
                                        )
                                        .pointerInput(entry.index) {
                                            detectDragGestures(
                                                onDragStart = { draggingIndex = entry.index; dragOffset = 0f },
                                                onDragEnd = {
                                                    val from = entry.index
                                                    val to = (from + (dragOffset / rowHeightPx).roundToInt()).coerceIn(currentIndex + 1, queue.lastIndex)
                                                    if (to != from) g.actions.moveQueueItem(from, to)
                                                    draggingIndex = null
                                                    dragOffset = 0f
                                                },
                                                onDragCancel = { draggingIndex = null; dragOffset = 0f },
                                            ) { change, amount ->
                                                change.consume()
                                                dragOffset += amount.y
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.DragHandle, "Drag to reorder", tint = c.textTertiary, modifier = Modifier.size(20.dp)) }
                            },
                        )
                    }
                }
            }
            if (restOfContext.isNotEmpty()) {
                item(key = "h-rest") {
                    QueueHeader(
                        if (shuffle) "Rest of ${sourceTitle ?: "the playlist"} · shuffled"
                        else "Later in ${sourceTitle ?: "the playlist"}",
                        count = restOfContext.size,
                    )
                }
                items(restOfContext, key = { "rc" + it.index + it.value.videoId }) { (i, song) ->
                    QueueRow(song, onClick = { playAt(i) })
                }
            }
            if (upcoming.isEmpty() && restOfContext.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = c.textTertiary, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (autoplay) "Autoplay will add similar songs when this one ends." else "Nothing else is queued.",
                            style = GlowType.secondary,
                            color = c.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

/** Autoplay on/off as a pill: filled when on. */
@Composable
private fun AutoplayPill(on: Boolean, onClick: () -> Unit) {
    val c = Glow.colors
    val bg by androidx.compose.animation.animateColorAsState(if (on) c.primary else c.glass, label = "autoplayBg")
    val fg by androidx.compose.animation.animateColorAsState(if (on) c.onPrimary else c.textSecondary, label = "autoplayFg")
    Row(
        Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .semantics { stateDescription = if (on) "On" else "Off" }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.AllInclusive, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Autoplay", style = GlowType.label, color = fg, maxLines = 1)
    }
}

/** Fades a scrolling list out at its edges instead of cutting rows in half. */
private fun Modifier.fadingEdges(top: Dp, bottom: Dp): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val t = top.toPx()
            val b = bottom.toPx()
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.Transparent,
                    (t / size.height) to Color.Black,
                    (1f - b / size.height) to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }

@Composable
private fun QueueHeader(text: String, count: Int = 0, totalMs: Long = 0L) {
    val c = Glow.colors
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            text,
            style = GlowType.body.copy(fontWeight = FontWeight.SemiBold),
            color = c.text,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val detail = buildList {
            if (count > 0) add(if (count == 1) "1 song" else "$count songs")
            if (totalMs >= 60_000L) add(formatQueueLength(totalMs))
        }.joinToString(" · ")
        if (detail.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(detail, style = GlowType.secondary.copy(fontSize = 12.sp), color = c.textTertiary, maxLines = 1)
        }
    }
}

private fun formatQueueLength(ms: Long): String {
    val minutes = ms / 60_000L
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

/** One queue row; swipe it away to take it out of the queue (a ✕ on TV, which can't swipe). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueRow(
    song: Song,
    subtitle: String = song.artist,
    dimmed: Boolean = false,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null,
    showRemove: Boolean = false,
    handle: (@Composable () -> Unit)? = null,
) {
    val c = Glow.colors
    val content: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.base.copy(alpha = 0.001f))
                .clickable(onClick = onClick)
                .padding(start = 4.dp, end = if (handle == null) 4.dp else 0.dp)
                .alpha(if (dimmed) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(song.thumbnailUrl, size = 48.dp, shape = RoundedCornerShape(8.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                GlowText(song.title, GlowType.body, maxLines = 1)
                GlowText(subtitle, GlowType.secondary, color = c.textSecondary, maxLines = 1)
            }
            SongMarks(song.videoId)
            song.durationText?.takeIf { it.isNotBlank() && handle == null }?.let {
                Text(it, style = GlowType.secondary.copy(fontSize = 12.sp), color = c.textTertiary, modifier = Modifier.padding(start = 8.dp))
            }
            if (onRemove != null && showRemove) IconTap(Icons.Rounded.Close, "Remove from queue", tint = c.textTertiary, size = 40.dp, iconSize = 18.dp, onClick = onRemove)
            handle?.invoke()
        }
    }
    if (onRemove == null) {
        content()
        return
    }
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value != SwipeToDismissBoxValue.Settled) onRemove()
        value != SwipeToDismissBoxValue.Settled
    })
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            // Only while a row is being swiped: the rows are see-through over the player's
            // background, so a red layer drawn underneath at rest showed through every one.
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(c.danger.copy(alpha = 0.25f)).padding(horizontal = 18.dp),
                    contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
                ) { Icon(Icons.Rounded.Delete, "Remove", tint = c.danger) }
            }
        },
    ) { content() }
}

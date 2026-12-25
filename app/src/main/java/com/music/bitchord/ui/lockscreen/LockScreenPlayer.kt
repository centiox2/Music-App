/*
 * Sonder's lock screen player: the player screen's look (the cover's liquid colours behind a
 * glassy layout), drawn over the keyguard by [LockScreenActivity].
 *
 * BitChord v1.12 brought the feature (its activity, controller and permission handling are used
 * as they are); this screen is Sonder's own, built from the app's Glow components rather than
 * BitChord's shared player UI.
 */
package com.music.bitchord.ui.lockscreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.glow.Cover
import com.music.bitchord.ui.glow.Glow
import com.music.bitchord.ui.glow.GlowType
import com.music.bitchord.ui.glow.IconTap
import com.music.bitchord.ui.glow.PlayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How far up (as a share of the screen) a swipe has to go to ask for the unlock. */
private const val UNLOCK_FRACTION = 0.18f

@Composable
internal fun LockScreenPlayer(
    unlockCancels: Int,
    onUnlock: () -> Unit,
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    val song = player.song
    val largeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    val tallArtwork by AppSettings.lockScreenTallArtwork.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // The swipe up: the whole layout follows the finger, then either asks the keyguard to step
    // aside or settles back. An unlock called off ([unlockCancels]) settles it back too.
    val lift = remember { Animatable(0f) }
    LaunchedEffect(unlockCancels) { if (unlockCancels > 0) lift.animateTo(0f, spring()) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val progress = (-lift.value / screenPx).coerceIn(0f, 1f)
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (-lift.value > screenPx * UNLOCK_FRACTION) {
                                    lift.animateTo(-screenPx * 0.35f, tween(160))
                                    onUnlock()
                                } else {
                                    lift.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { lift.animateTo(0f, spring()) } },
                    ) { change, dy ->
                        change.consume()
                        scope.launch { lift.snapTo((lift.value + dy).coerceIn(-screenPx, 0f)) }
                    }
                }
                .graphicsLayer {
                    translationY = lift.value * 0.5f
                    alpha = 1f - progress * 1.6f
                },
        ) {
            if (song != null) PlayerBackdrop(song) else Box(Modifier.fillMaxSize().background(Glow.colors.base))
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(if (largeClock) 28.dp else 18.dp))
                LockClock(large = largeClock)
                Spacer(Modifier.weight(1f))
                if (song == null) {
                    NothingPlaying()
                } else {
                    SwipeCover(
                        url = song.thumbnailUrl,
                        key = song.videoId,
                        size = if (tallArtwork) 300.dp else 220.dp,
                        onNext = { controller?.seekToNext() },
                        onPrevious = { controller?.seekToPrevious() },
                    )
                    Spacer(Modifier.height(28.dp))
                    Crossfade(song.videoId, label = "lockCredits") { _ ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                song.title,
                                style = GlowType.playerTitle,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                song.artist,
                                style = GlowType.bodyRegular.copy(fontSize = 17.sp),
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val positionMs = rememberLockPosition(controller, player.isPlaying)
                    CurrentLyricLine(song, player.durationMs, positionMs)
                    Spacer(Modifier.height(18.dp))
                    LockSeekBar(
                        positionMs = positionMs,
                        durationMs = player.durationMs,
                        onSeek = { controller?.seekTo(it) },
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconTap(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, size = 60.dp, iconSize = 38.dp, enabled = player.hasPrevious || player.position.positionMs > 3_000L) {
                            controller?.seekToPrevious()
                        }
                        IconTap(
                            if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (player.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            size = 76.dp,
                            iconSize = 54.dp,
                        ) {
                            val c = controller ?: return@IconTap
                            if (c.isPlaying) c.pause() else c.play()
                        }
                        IconTap(Icons.Rounded.SkipNext, "Next", tint = Color.White, size = 60.dp, iconSize = 38.dp, enabled = player.hasNext) {
                            controller?.seekToNext()
                        }
                    }
                }
                Spacer(Modifier.weight(0.6f))
                BottomRow(
                    quickActions = quickActions,
                    torchAvailable = torchAvailable,
                    torchOn = torchOn,
                    onToggleTorch = onToggleTorch,
                    onOpenApp = onOpenApp,
                    onUnlock = onUnlock,
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** The time, big and light like the system's, and the date under it. */
@Composable
private fun LockClock(large: Boolean) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (isActive) {
            now = System.currentTimeMillis()
            // Wake on the minute rather than polling.
            delay(60_000L - now % 60_000L + 50L)
        }
    }
    val context = LocalContext.current
    val is24 = remember(context) { android.text.format.DateFormat.is24HourFormat(context) }
    val time = remember(now, is24) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now))
    }
    val date = remember(now) { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            date,
            style = GlowType.body.copy(fontSize = if (large) 18.sp else 15.sp, fontWeight = FontWeight.SemiBold),
            color = Color.White.copy(alpha = 0.85f),
        )
        Text(
            time,
            style = GlowType.hero.copy(
                fontSize = if (large) 92.sp else 56.sp,
                lineHeight = if (large) 96.sp else 60.sp,
                fontWeight = if (large) FontWeight.SemiBold else FontWeight.Bold,
            ),
            color = Color.White.copy(alpha = 0.95f),
        )
    }
}

/** The cover; a swipe sideways skips, as on the player screen. */
@Composable
private fun SwipeCover(
    url: String?,
    key: String,
    size: androidx.compose.ui.unit.Dp,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(dragX, label = "lockSwipe")
    Box(
        Modifier
            .graphicsLayer {
                translationX = offset * 0.4f
                rotationZ = offset * 0.004f
            }
            .pointerInput(key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragX < -160f -> onNext()
                            dragX > 160f -> onPrevious()
                        }
                        dragX = 0f
                    },
                    onDragCancel = { dragX = 0f },
                ) { change, dx ->
                    change.consume()
                    dragX += dx
                }
            },
    ) {
        Crossfade(url, label = "lockCover") { shown ->
            Cover(shown, size = size, shape = RoundedCornerShape(14.dp))
        }
    }
}

@Composable
private fun NothingPlaying() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("Nothing playing", style = GlowType.title, color = Color.White)
    }
}

/** The playhead, read from the session about four times a second while playing. */
@Composable
private fun rememberLockPosition(controller: androidx.media3.session.MediaController?, playing: Boolean): Long {
    var position by remember { mutableLongStateOf(controller?.currentPosition ?: 0L) }
    LaunchedEffect(controller, playing) {
        val c = controller ?: return@LaunchedEffect
        position = c.currentPosition
        while (isActive && playing) {
            delay(250L)
            position = c.currentPosition
        }
    }
    return position
}

/** The synced line being sung, when the song has timed lyrics; nothing otherwise. */
@Composable
private fun CurrentLyricLine(song: com.music.bitchord.data.model.Song, durationMs: Long, positionMs: Long) {
    val context = LocalContext.current
    var lines by remember(song.videoId) { mutableStateOf<List<com.metrolist.shared.model.LyricsEntry>?>(null) }
    LaunchedEffect(song.videoId) {
        lines = withContext(Dispatchers.IO) {
            runCatching {
                com.metrolist.shared.repository.SonderLyricsRepository.linesFor(
                    context, song.videoId, song.title, song.artist, durationMs.takeIf { it > 0 } ?: song.durationMillis(), song.albumName, song.localUri,
                )?.filterNot { it.isBackground }
            }.getOrNull()
        }
    }
    val text = lines?.lastOrNull { it.time <= positionMs }?.text?.takeIf { it.isNotBlank() }
    Box(Modifier.fillMaxWidth().height(52.dp).padding(top = 10.dp)) {
        AnimatedVisibility(text != null, enter = fadeIn(), exit = fadeOut()) {
            Crossfade(text, label = "lockLyric") { shown ->
                Text(
                    shown.orEmpty(),
                    style = GlowType.body.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A thin bar like the player's; drag or tap to seek, the times under it. */
@Composable
private fun LockSeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val height by animateFloatAsState(if (dragFraction != null) 10f else 6f, label = "lockSeekHeight")
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics { contentDescription = "Seek" }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { f -> if (durationMs > 0) onSeek((f * durationMs).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0) onSeek(((offset.x / size.width).coerceIn(0f, 1f) * durationMs).toLong())
                    }
                }
                .drawBehind {
                    val h = height.dp.toPx()
                    val top = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(0f, top), Size(size.width, h), radius)
                    drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(0f, top), Size(size.width * fraction, h), radius)
                },
        )
        Row(Modifier.fillMaxWidth()) {
            Text(formatTime(dragFraction?.let { (it * durationMs).toLong() } ?: positionMs), style = GlowType.caption, color = Color.White.copy(alpha = 0.6f))
            Spacer(Modifier.weight(1f))
            Text(
                if (durationMs > 0) "-" + formatTime((durationMs - (dragFraction?.let { (it * durationMs).toLong() } ?: positionMs)).coerceAtLeast(0L)) else "",
                style = GlowType.caption,
                color = Color.White.copy(alpha = 0.6f),
            )
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** The torch and "open Sonder" either side, as the system lock screen has them, and the swipe hint. */
@Composable
private fun BottomRow(
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
    onUnlock: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (quickActions && torchAvailable) {
            QuickAction(if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, if (torchOn) "Turn off torch" else "Turn on torch", on = torchOn, onClick = onToggleTorch)
        } else {
            Spacer(Modifier.size(54.dp))
        }
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconTap(Icons.Rounded.KeyboardArrowUp, "Unlock", tint = Color.White.copy(alpha = 0.75f), size = 36.dp, iconSize = 28.dp, onClick = onUnlock)
            Text(
                "Swipe up to unlock",
                style = GlowType.secondary,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
        if (quickActions) {
            QuickAction(Icons.Rounded.MusicNote, "Open Sonder", on = false, onClick = onOpenApp)
        } else {
            Spacer(Modifier.size(54.dp))
        }
    }
}

@Composable
private fun QuickAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(54.dp).clip(CircleShape).background(if (on) Color.White.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        IconTap(icon, label, tint = if (on) Color.Black else Color.White, size = 54.dp, iconSize = 24.dp, onClick = onClick)
    }
}

/** Sonder's dark Glow colours and type, whatever the app's own theme: a lock screen is dark. */
@Composable
internal fun LockScreenTheme(content: @Composable () -> Unit) {
    val colors = com.music.bitchord.ui.glow.DarkGlowColors
    androidx.compose.runtime.CompositionLocalProvider(com.music.bitchord.ui.glow.LocalGlowColors provides colors) {
        androidx.compose.material3.MaterialTheme(
            colorScheme = androidx.compose.material3.darkColorScheme(
                background = colors.base, surface = colors.base, onBackground = colors.text, onSurface = colors.text,
                primary = colors.primary, onPrimary = colors.onPrimary,
            ),
            content = content,
        )
    }
}

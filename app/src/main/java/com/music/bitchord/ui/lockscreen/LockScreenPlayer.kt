/*
 * Sonder's lock screen player, in the manner of Apple Music's: the cover's colours fill the
 * screen behind the clock, the artwork sits large and shrinks back when paused, and the
 * credits, a thin scrubber, the transport and a volume slider sit under it. The torch and Sonder
 * buttons take the bottom corners, with the home bar between them to swipe up and unlock.
 *
 * BitChord v1.12 brought the feature (its activity, controller and permission handling are used
 * as they are); this screen is Sonder's own, built from the app's Glow pieces.
 */
package com.music.bitchord.ui.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.glow.Cover
import com.music.bitchord.ui.glow.Glow
import com.music.bitchord.ui.glow.GlowType
import com.music.bitchord.ui.glow.PlayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How far up (as a share of the screen) a swipe has to go to ask for the unlock. */
private const val UNLOCK_FRACTION = 0.16f

/** The dim white of every secondary label, as Apple's vibrant labels read over a cover. */
private val Secondary = Color.White.copy(alpha = 0.62f)

@OptIn(ExperimentalLayoutApi::class)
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
    val positionMs = rememberLockPosition(controller, player.isPlaying)
    LockScreenContent(
        song = player.song,
        playing = player.isPlaying,
        positionMs = positionMs,
        durationMs = player.durationMs,
        hasNext = player.hasNext,
        onPrevious = { controller?.seekToPrevious() },
        onPlayPause = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
        onNext = { controller?.seekToNext() },
        onSeek = { controller?.seekTo(it) },
        unlockCancels = unlockCancels,
        onUnlock = onUnlock,
        quickActions = quickActions,
        torchAvailable = torchAvailable,
        torchOn = torchOn,
        onToggleTorch = onToggleTorch,
        onOpenApp = onOpenApp,
    )
}

/** The screen itself, fed by [LockScreenPlayer]'s session (and by screenshot tests). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockScreenContent(
    song: com.music.bitchord.data.model.Song?,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    unlockCancels: Int,
    onUnlock: () -> Unit,
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val largeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    val largeArt by AppSettings.lockScreenTallArtwork.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // The swipe up: everything follows the finger and fades, then either asks the keyguard to
    // step aside or springs back. An unlock called off ([unlockCancels]) springs it back too.
    val lift = remember { Animatable(0f) }
    LaunchedEffect(unlockCancels) { if (unlockCancels > 0) lift.animateTo(0f, spring()) }
    // The bottom bar sits above the gesture area whether or not the system bar shows.
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val screenPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val progress = (-lift.value / screenPx).coerceIn(0f, 1f)
        val compact = maxHeight < 700.dp
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (-lift.value > screenPx * UNLOCK_FRACTION) {
                                    lift.animateTo(-screenPx * 0.3f, tween(140))
                                    onUnlock()
                                } else {
                                    lift.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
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
                    translationY = lift.value * 0.45f
                    alpha = 1f - progress * 1.8f
                },
        ) {
            if (song != null) PlayerBackdrop(song) else Box(Modifier.fillMaxSize().background(Glow.colors.base))
            // A little more shade at the top for the clock, as the lock screen has.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.3f to Color.Transparent, 1f to Color.Transparent),
                ),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(bottom = bottomInset)
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(if (compact) 6.dp else 14.dp))
                LockClock(large = largeClock && !compact)
                Spacer(Modifier.weight(1f))
                if (song == null) {
                    NothingPlaying()
                    Spacer(Modifier.weight(1f))
                } else {
                    val artMax = if (largeArt) 340.dp else 260.dp
                    SwipeArtwork(
                        url = song.thumbnailUrl,
                        key = song.videoId,
                        playing = playing,
                        modifier = Modifier.widthIn(max = if (compact) artMax - 60.dp else artMax).fillMaxWidth(),
                        onNext = onNext,
                        onPrevious = onPrevious,
                    )
                    Spacer(Modifier.height(if (compact) 18.dp else 30.dp))
                    Crossfade(song.videoId, label = "lockCredits", modifier = Modifier.fillMaxWidth()) { _ ->
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                song.title,
                                style = GlowType.title.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                song.artist,
                                style = GlowType.bodyRegular.copy(fontSize = 19.sp, lineHeight = 24.sp),
                                color = Secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(if (compact) 14.dp else 22.dp))
                    LockScrubber(positionMs = positionMs, durationMs = durationMs, onSeek = onSeek)
                    Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TransportButton(Icons.Rounded.FastRewind, "Previous", 44.dp, onClick = onPrevious)
                        TransportButton(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (playing) "Pause" else "Play",
                            54.dp,
                            onClick = onPlayPause,
                        )
                        TransportButton(Icons.Rounded.FastForward, "Next", 44.dp, enabled = hasNext, onClick = onNext)
                    }
                    Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                    VolumeSlider()
                    Spacer(Modifier.weight(0.5f))
                }
                BottomBar(
                    quickActions = quickActions,
                    torchAvailable = torchAvailable,
                    torchOn = torchOn,
                    onToggleTorch = onToggleTorch,
                    onOpenApp = onOpenApp,
                    onUnlock = onUnlock,
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

/** The date over a large, heavy clock, like the lock screen it stands over. */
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
    val time = remember(now, is24) { SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.getDefault()).format(Date(now)) }
    val date = remember(now) { SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now)) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(date, style = GlowType.body.copy(fontSize = if (large) 19.sp else 16.sp, fontWeight = FontWeight.SemiBold), color = Color.White.copy(alpha = 0.82f))
        Text(
            time,
            style = GlowType.hero.copy(
                fontSize = if (large) 96.sp else 64.sp,
                lineHeight = if (large) 100.sp else 68.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp,
            ),
            color = Color.White.copy(alpha = 0.9f),
        )
    }
}

/**
 * The cover, full size while playing and shrunk back while paused, as Apple's player does; a
 * swipe sideways skips.
 */
@Composable
private fun SwipeArtwork(
    url: String?,
    key: String,
    playing: Boolean,
    modifier: Modifier,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    var dragX by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(dragX, label = "lockSwipe")
    val scale by animateFloatAsState(
        if (playing) 1f else 0.82f,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "lockArtScale",
    )
    Box(
        modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset * 0.4f
                rotationZ = offset * 0.003f
            }
            .shadow(if (playing) 30.dp else 14.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            dragX < -150f -> onNext()
                            dragX > 150f -> onPrevious()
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
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = maxWidth
            Crossfade(url, label = "lockCover") { shown ->
                Cover(shown, size = side, shape = RoundedCornerShape(12.dp), px = 1080)
            }
        }
    }
}

@Composable
private fun NothingPlaying() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(120.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, null, tint = Secondary, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Not Playing", style = GlowType.title, color = Color.White)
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

/**
 * A thin bar that thickens under the finger, elapsed and remaining time under it; drag or tap
 * to seek. The times brighten while dragging, as Apple's do.
 */
@Composable
private fun LockScrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val dragging = dragFraction != null
    val fraction = dragFraction ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val thickness by animateFloatAsState(if (dragging) 11f else 6f, spring(stiffness = Spring.StiffnessMedium), label = "lockScrub")
    val shownMs = dragFraction?.let { (it * durationMs).toLong() } ?: positionMs
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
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
                    val h = thickness.dp.toPx()
                    val top = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, h), radius)
                    drawRoundRect(Color.White.copy(alpha = if (dragging) 1f else 0.72f), Offset(0f, top), Size(size.width * fraction, h), radius)
                },
        )
        Row(Modifier.fillMaxWidth()) {
            val timeColor = if (dragging) Color.White else Secondary
            Text(formatTime(shownMs), style = GlowType.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = timeColor)
            Spacer(Modifier.weight(1f))
            if (durationMs > 0) {
                Text("-" + formatTime((durationMs - shownMs).coerceAtLeast(0L)), style = GlowType.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), color = timeColor)
            }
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

/** A bare glyph that dips and dims under the finger, as Apple's transport does. */
@Composable
private fun TransportButton(icon: ImageVector, label: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "lockPress")
    Box(
        Modifier
            .size(size + 28.dp)
            .clip(CircleShape)
            .semantics { contentDescription = label }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            null,
            tint = Color.White.copy(alpha = if (!enabled) 0.35f else if (pressed) 0.7f else 1f),
            modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale },
        )
    }
}

/** The phone's media volume, as the slider under Apple's transport; follows the volume keys too. */
@Composable
private fun VolumeSlider() {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager } ?: return
    val max = remember(audio) { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    DisposableEffect(audio) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            }
        }
        // The platform's volume broadcast; sent by the system only.
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: (volume.toFloat() / max)
    val thickness by animateFloatAsState(if (dragFraction != null) 11f else 6f, label = "lockVolume")
    fun set(f: Float) {
        val level = (f * max).let { kotlin.math.round(it).toInt() }.coerceIn(0, max)
        if (level != volume) {
            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0) }
            volume = level
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Rounded.VolumeDown, null, tint = Secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .height(26.dp)
                .semantics { contentDescription = "Volume" }
                .pointerInput(max) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragFraction = (it.x / size.width).coerceIn(0f, 1f).also(::set) },
                        onDragEnd = { dragFraction = null },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f).also(::set)
                    }
                }
                .pointerInput(max) { detectTapGestures { set((it.x / size.width).coerceIn(0f, 1f)) } }
                .drawBehind {
                    val h = thickness.dp.toPx()
                    val top = (size.height - h) / 2f
                    val radius = CornerRadius(h / 2f)
                    drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, h), radius)
                    drawRoundRect(Color.White.copy(alpha = 0.72f), Offset(0f, top), Size(size.width * fraction, h), radius)
                },
        )
        Spacer(Modifier.width(10.dp))
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Secondary, modifier = Modifier.size(18.dp))
    }
}

/** The torch and Sonder in the bottom corners, the home bar between them to swipe up on. */
@Composable
private fun BottomBar(
    quickActions: Boolean,
    torchAvailable: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    onOpenApp: () -> Unit,
    onUnlock: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (quickActions && torchAvailable) {
            CornerButton(if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff, if (torchOn) "Turn off torch" else "Turn on torch", on = torchOn, onClick = onToggleTorch)
        } else {
            Spacer(Modifier.size(52.dp))
        }
        Box(
            Modifier
                .weight(1f)
                .height(52.dp)
                .pointerInput(Unit) { detectTapGestures { onUnlock() } },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(136.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
        }
        if (quickActions) {
            CornerButton(Icons.Rounded.MusicNote, "Open Sonder", on = false, onClick = onOpenApp)
        } else {
            Spacer(Modifier.size(52.dp))
        }
    }
}

@Composable
private fun CornerButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 1.12f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "lockCorner")
    Box(
        Modifier
            .size(52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(if (on) Color.White else Color.Black.copy(alpha = 0.32f))
            .semantics { contentDescription = label }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (on) Color.Black else Color.White, modifier = Modifier.size(24.dp))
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

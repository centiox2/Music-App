package com.sonder.ui.glow

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonder.backend.settings.AppSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The app's small motions, in one place so they all feel alike and all stand
 * down together when Reduce motion is on.
 */
object GlowMotion {
    /** Presses and toggles: quick, with a little give. */
    val press = spring<Float>(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
    /** Things settling into place. */
    val settle = spring<Float>(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow)
}

@Composable
fun rememberReduceMotion(): Boolean {
    val reduce by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val lowMemory by AppSettings.lowMemoryMode.collectAsStateWithLifecycle()
    val motion by com.sonder.backend.data.PerformanceProfile.motion.collectAsStateWithLifecycle()
    return reduce || lowMemory || !motion
}

/**
 * Shrinks a little while pressed and springs back on release: the touch
 * response every tappable card, button and cover in the app shares.
 */
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.94f): Modifier = composed {
    val reduce = rememberReduceMotion()
    val isPressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed && !reduce) pressed else 1f, GlowMotion.press, label = "pressScale")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Fades and lifts an item in the first time it appears, a beat after the one
 * before it, so a screen of shelves or rows arrives as a cascade instead of
 * all at once. Items scrolled into view later just appear.
 */
fun Modifier.staggeredEntrance(index: Int, key: Any? = Unit): Modifier = composed {
    val reduce = rememberReduceMotion()
    var shown by rememberSaveable(key) { mutableBooleanSaver(reduce || index > 12) }
    val progress = remember(key) { Animatable(if (shown) 1f else 0f) }
    val lift = with(LocalDensity.current) { 18.dp.toPx() }
    LaunchedEffect(key) {
        if (!shown) {
            delay((index * 45L).coerceAtMost(400L))
            progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
            shown = true
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * lift
    }
}

private fun mutableBooleanSaver(value: Boolean) = androidx.compose.runtime.mutableStateOf(value)

/**
 * A light tick for play, skip and like — off when the user turned haptics off.
 */
@Composable
fun rememberHaptic(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    val enabled by GlowPrefs.haptics.collectAsStateWithLifecycle()
    return remember(haptics, enabled) {
        { if (enabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
}

/**
 * A pop: grows past full size and settles, for a heart that's just been
 * filled or a button that's just changed state. Runs each time [trigger] changes.
 */
fun Modifier.popOnChange(trigger: Any?, enabled: Boolean = true): Modifier = composed {
    val reduce = rememberReduceMotion()
    val scale = remember { Animatable(1f) }
    var first by remember { androidx.compose.runtime.mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (reduce || !enabled) return@LaunchedEffect
        launch {
            scale.snapTo(0.8f)
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        }
    }
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * A song change, and which way it went: forward (next, or the queue moving on by itself) or back.
 * The player's artwork, title and the mini player slide the way the queue moved, so a skip reads
 * as moving along the queue rather than one picture fading into another.
 */
data class TrackKey(val videoId: String, val queueIndex: Int)

/** +1 when [target] comes after [initial] in the queue, -1 when before. */
fun trackDirection(initial: TrackKey, target: TrackKey): Int = if (target.queueIndex >= initial.queueIndex) 1 else -1

/** The artwork's song change: the new cover springs in from the side the queue moved towards. */
fun AnimatedContentTransitionScope<TrackKey>.artworkSwap(reduce: Boolean): ContentTransform {
    if (reduce) return fadeIn(tween(220)) togetherWith fadeOut(tween(180))
    val dir = trackDirection(initialState, targetState)
    val slide = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 380f)
    val enter = slideInHorizontally(slide) { (it * 0.55f).toInt() * dir } +
        fadeIn(tween(260)) +
        scaleIn(spring(dampingRatio = 0.8f, stiffness = 380f), initialScale = 0.9f)
    val exit = slideOutHorizontally(slide) { -(it * 0.55f).toInt() * dir } +
        fadeOut(tween(200)) +
        scaleOut(tween(260), targetScale = 0.9f)
    return (enter togetherWith exit).using(SizeTransform(clip = false))
}

/** Text that changes with the song (titles, artists): a short slide the same way as the artwork. */
fun AnimatedContentTransitionScope<TrackKey>.textSwap(reduce: Boolean): ContentTransform {
    if (reduce) return fadeIn(tween(200)) togetherWith fadeOut(tween(150))
    val dir = trackDirection(initialState, targetState)
    val slide = spring<IntOffset>(dampingRatio = 0.9f, stiffness = 420f)
    return (
        (slideInHorizontally(slide) { (it / 5) * dir } + fadeIn(tween(240, 60))) togetherWith
            (slideOutHorizontally(slide) { -(it / 5) * dir } + fadeOut(tween(140)))
        ).using(SizeTransform(clip = false))
}

package com.music.bitchord.ui.player

import coil3.PlatformContext

/*
 * BitChord's AutoMix artwork transition lives in its own player UI, which Sonder doesn't use.
 * The engine still records these choices (both off by default) and calls the two hooks below,
 * so they are kept here with the same names: the preferences as data, the hooks as no-ops.
 */

/** Saved choices plus in-memory fences for mixes interrupted by a preference change. */
data class AutoMixArtworkPreferences(
    val artTransition: Boolean = false,
    val miniPlayerTransition: Boolean = false,
    val skipArtworkThrough: Long = 0L,
    val skipMiniThrough: Long = 0L,
) {
    fun allows(automix: Boolean, generation: Long, mini: Boolean = false): Boolean =
        automix && (if (mini) miniPlayerTransition else artTransition) &&
            generation > (if (mini) skipMiniThrough else skipArtworkThrough)
}

/** Sonder has no AutoMix artwork transition, so there is nothing to warm. */
@Suppress("UNUSED_PARAMETER")
suspend fun prefetchAutoMixArtwork(
    context: PlatformContext,
    imageUrl: String,
    generation: Long,
    prepareCover: (Long) -> Boolean,
    prepareMiniCover: (Long) -> Boolean,
    isStillArmed: (Long) -> Boolean,
) = Unit

/** Nothing is held for a transition, so nothing needs discarding. */
@Suppress("UNUSED_PARAMETER")
fun discardBlockedAutoMixAmbient(allows: (Long) -> Boolean) = Unit

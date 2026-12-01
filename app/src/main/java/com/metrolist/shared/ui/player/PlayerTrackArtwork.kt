package com.metrolist.shared.ui.player

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import coil3.Image

internal data class PlayerTrackArtwork(
    val url: String?,
    val image: Image? = null,
    val bitmap: ImageBitmap? = null,
)

/** The playing cover already decoded by the player, when there is one. Sonder leaves it to Coil. */
internal val LocalPlayerTrackArtwork = compositionLocalOf<PlayerTrackArtwork?> { null }

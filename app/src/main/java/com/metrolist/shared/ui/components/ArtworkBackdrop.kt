package com.metrolist.shared.ui.components

import coil3.PlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware

// Coil keys ignore size; add a discriminator so this reduced image cannot replace the full-size one.
internal fun artworkBackdropRequest(
    context: PlatformContext,
    url: String?,
): ImageRequest =
    ImageRequest
        .Builder(context)
        .data(url)
        .size(256, 256)
        .memoryCacheKeyExtra("artwork_backdrop", "256")
        // The pixels are read to measure the cover's colours.
        .allowHardware(false)
        .build()

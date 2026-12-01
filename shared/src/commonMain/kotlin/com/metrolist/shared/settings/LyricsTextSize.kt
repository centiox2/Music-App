package com.metrolist.shared.settings

val LyricsTextSizeRange = 12f..56f

internal fun zoomedLyricsTextSize(
    size: Float,
    zoom: Float,
): Float = if (zoom.isFinite() && zoom > 0f) (size * zoom).coerceIn(LyricsTextSizeRange) else size

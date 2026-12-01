package com.metrolist.shared.ui.playback

import androidx.compose.ui.Modifier

/** Metrolist keeps media keys away from a focused text field on desktop; Android needs nothing. */
fun Modifier.retainPlaybackKeyFocus(): Modifier = this

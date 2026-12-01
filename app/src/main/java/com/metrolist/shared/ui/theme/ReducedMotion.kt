package com.metrolist.shared.ui.theme

import androidx.compose.runtime.Composable
import com.music.bitchord.data.settings.AppSettings
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/** Follows Sonder's "Reduce motion" setting. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val reduce by AppSettings.reduceAnimation.collectAsState()
    return reduce
}

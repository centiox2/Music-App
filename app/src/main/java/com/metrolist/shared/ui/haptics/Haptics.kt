package com.metrolist.shared.ui.haptics

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import com.music.bitchord.ui.glow.GlowPrefs

enum class HapticEvent { PRESS, TOGGLE_ON, TOGGLE_OFF, TICK }

/** Metrolist's haptics, through the view, and only while Sonder's "Haptic feedback" is on. */
class MetrolistHaptics(private val view: View) {
    fun perform(event: HapticEvent) {
        if (!GlowPrefs.haptics.value) return
        view.performHapticFeedback(
            when (event) {
                HapticEvent.TICK -> HapticFeedbackConstants.CLOCK_TICK
                else -> HapticFeedbackConstants.VIRTUAL_KEY
            },
        )
    }

    fun toggle(on: Boolean) = perform(if (on) HapticEvent.TOGGLE_ON else HapticEvent.TOGGLE_OFF)
}

@Composable
fun rememberMetrolistHaptics(): MetrolistHaptics {
    val view = LocalView.current
    return remember(view) { MetrolistHaptics(view) }
}

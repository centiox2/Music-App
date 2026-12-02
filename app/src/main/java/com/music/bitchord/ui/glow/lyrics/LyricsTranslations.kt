package com.music.bitchord.ui.glow.lyrics

import com.metrolist.shared.settings.Settings

/**
 * The player's translate button: shows or hides Metrolist's translations, and the first time
 * turns translation on so there is something to show (Google Translate needs no setup).
 */
fun toggleLyricsTranslations() {
    val s = Settings.shared
    val on = !s.lyricsShowTranslations
    s.lyricsShowTranslations = on
    if (on && !s.lyricsAiTranslationEnabled) s.lyricsAiTranslationEnabled = true
}

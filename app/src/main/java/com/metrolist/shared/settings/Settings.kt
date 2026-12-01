package com.metrolist.shared.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Metrolist's lyrics preferences, under the names its ported code reads (`Settings.shared.…`).
 * Each one is Compose state, so the lyrics view redraws when a setting changes, and is kept in
 * its own preferences file. Sonder's settings pages write them through the same properties.
 */
class Settings private constructor() {
    private var prefs: SharedPreferences? = null

    private inner class Pref<T>(private val key: String, private val default: T) : ReadWriteProperty<Any?, T> {
        private var state = mutableStateOf<T?>(null)
        private var loaded = false

        @Suppress("UNCHECKED_CAST")
        private fun read(): T {
            val p = prefs ?: return default
            if (!p.contains(key)) return default
            return runCatching {
                when (default) {
                    is Boolean -> p.getBoolean(key, default)
                    is Int -> p.getInt(key, default)
                    is Long -> p.getLong(key, default)
                    is Float -> p.getFloat(key, default)
                    is String -> p.getString(key, default)
                    else -> default
                } as T
            }.getOrDefault(default)
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>): T {
            if (!loaded && prefs != null) {
                loaded = true
                state.value = read()
            }
            @Suppress("UNCHECKED_CAST")
            return (state.value ?: default) as T
        }

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            loaded = true
            state.value = value
            prefs?.edit()?.apply {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                }
            }?.apply()
        }

        fun reset() {
            loaded = true
            state.value = default
            prefs?.edit()?.remove(key)?.apply()
        }
    }

    private val all = mutableListOf<Pref<*>>()

    private fun <T> pref(key: String, default: T): Pref<T> = Pref(key, default).also { all += it }

    // ---- Lyrics display (Metrolist's Settings.kt, lyrics section) ----
    var globalLyricsOffsetMs by pref("global_lyrics_offset_ms", 0)
    var lyricsAnimationStyle by pref("lyrics_animation_style", "Apple")
    var lyricsTextSize by pref("lyrics_text_size", 36f)
    var lyricsLineSpacing by pref("lyrics_line_spacing", 1.3f)
    var lyricsPlusLighter by pref("lyrics_plus_lighter", true)
    var lyricsNeutralColor by pref("lyrics_neutral_color", false)
    var lyricsAlwaysShowBackgroundLines by pref("lyrics_always_show_background_lines", false)
    var lyricsClickToSeek by pref("lyrics_click_to_seek", true)
    var lyricsActiveByRealTiming by pref("lyrics_active_by_real_timing", false)
    var lyricsProgressiveBlur by pref("lyrics_progressive_blur", false)
    var lyricsTextPosition by pref("lyrics_text_position", "CENTER")
    var lyricsAutoScroll by pref("lyrics_auto_scroll", true)
    var respectAgentPositioning by pref("respect_agent_positioning", true)

    // ---- Sources (Metrolist's provider settings) ----
    var lyricsProviderOrder by pref(
        "lyrics_provider_order",
        com.metrolist.shared.model.LyricsProvider.userConfigurable.joinToString(",") { it.name },
    )
    var lyricsEnabledProviders by pref("lyrics_enabled_providers", "")
    var lyricsYoutubeCaptionsEnabled by pref("lyrics_youtube_captions_enabled", true)
    var preferWordSyncedLyrics by pref("prefer_word_synced_lyrics", true)

    // ---- Translation and romanization ----
    var lyricsShowTranslations by pref("lyrics_show_translations", false)
    var lyricsAiTranslationEnabled by pref("lyrics_ai_translation_enabled", false)
    var lyricsAiProvider by pref("lyrics_ai_provider", "Google")
    var lyricsAiModel by pref("lyrics_ai_model", "")
    var lyricsAiActivationMode by pref("lyrics_ai_activation_mode", "Automatic")
    var lyricsAiTargetLanguage by pref("lyrics_ai_target_language", "device")
    var lyricsRomanizationEnabled by pref("lyrics_romanization_enabled", false)
    var lyricsRomanizeAsMain by pref("lyrics_romanize_as_main", false)
    var lyricsShowOriginalLyrics by pref("lyrics_show_original_lyrics", true)
    val isLyricsRomanizationActive: Boolean
        get() = lyricsRomanizationEnabled
    var lyricsSyllableRomanizationEnabled by pref("lyrics_syllable_romanization_enabled", true)
    var lyricsRomanizeCyrillicByLine by pref("lyrics_romanize_cyrillic_by_line", false)
    var lyricsRomanizeLanguages by pref(
        "lyrics_romanize_languages",
        "Japanese:true,Korean:true,Chinese:true,Arabic:true,Hindi:true,Punjabi:true,Thai:true,Russian:true,Ukrainian:true,Serbian:true,Bulgarian:true,Belarusian:true,Kyrgyz:true,Macedonian:true",
    )

    // ---- Player context the lyrics read ----
    /** Sonder plays at normal speed; the player's own speed is passed in where it differs. */
    var playbackSpeed by pref("playback_speed_for_lyrics", 1f)
    var playerBackgroundStyleName by pref("player_background_style", PlayerBackgroundStyle.LIQUID.name)
    var playerBackgroundStyle: PlayerBackgroundStyle
        get() = runCatching { PlayerBackgroundStyle.valueOf(playerBackgroundStyleName) }.getOrDefault(PlayerBackgroundStyle.LIQUID)
        set(value) { playerBackgroundStyleName = value.name }
    var contentCountry by pref("content_country", "")

    /** Back to Metrolist's defaults, for "Reset lyrics settings". */
    fun resetLyrics() = all.forEach { it.reset() }

    companion object {
        val shared = Settings()

        fun init(context: Context) {
            shared.prefs = context.applicationContext.getSharedPreferences("metrolist_lyrics", Context.MODE_PRIVATE)
        }
    }
}

enum class PlayerBackgroundStyle {
    BLURRED_ARTWORK,
    SOLID,
    GRADIENT,
    ANIMATED_GRADIENT,
    LIQUID,
}

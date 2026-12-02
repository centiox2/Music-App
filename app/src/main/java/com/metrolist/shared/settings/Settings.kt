package com.metrolist.shared.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.metrolist.shared.api.lyrics.AiProviderPresets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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

    // ---- Translation (Metrolist's AI translation settings) ----
    var lyricsShowTranslations by pref("lyrics_show_translations", false)
    var lyricsShareImageStyle by pref("lyrics_share_image_style", "")
    var lyricsAiTranslationEnabled by pref("lyrics_ai_translation_enabled", false)
    var lyricsAiProvider by pref("lyrics_ai_provider", "Google Translate")
    var lyricsAiApiKey by pref("lyrics_ai_api_key", "")
    var lyricsOpenRouterOAuthKey by pref("lyrics_openrouter_oauth_key", "")
    var lyricsAiApiKeys by pref("lyrics_ai_api_keys", "")

    fun lyricsAiApiKeyFor(provider: String): String =
        lyricsAiApiKeys
            .takeIf(String::isNotBlank)
            ?.let { runCatching { Json.parseToJsonElement(it).jsonObject[provider]?.jsonPrimitive?.contentOrNull }.getOrNull() }
            ?: lyricsAiApiKey.takeIf { provider == lyricsAiProvider && lyricsAiApiKeys.isBlank() }.orEmpty()

    fun setLyricsAiApiKey(provider: String, key: String) {
        val current =
            lyricsAiApiKeys
                .takeIf(String::isNotBlank)
                ?.let { runCatching { Json.parseToJsonElement(it).jsonObject.mapValues { (_, v) -> v.jsonPrimitive.content } }.getOrNull() }
                ?: lyricsAiApiKey.takeIf(String::isNotBlank)?.let { mapOf(lyricsAiProvider to it) }.orEmpty()
        lyricsAiApiKeys =
            JsonObject((current + (provider to key)).filterValues(String::isNotBlank).mapValues { JsonPrimitive(it.value) }).toString()
    }

    fun lyricsAiCredentials(provider: String): Pair<String, String> =
        if (provider == "OpenRouter") {
            lyricsOpenRouterOAuthKey.takeIf(String::isNotBlank)?.let { it to "https://openrouter.ai/api/v1/chat/completions" }
                ?: (lyricsAiApiKeyFor(provider) to lyricsAiBaseUrl)
        } else {
            val baseUrl =
                if (provider == "Gemini" && lyricsAiBaseUrl == AiProviderPresets.LEGACY_GEMINI_ENDPOINT) {
                    AiProviderPresets.find("Gemini")?.endpoint ?: lyricsAiBaseUrl
                } else {
                    lyricsAiBaseUrl
                }
            lyricsAiApiKeyFor(provider) to baseUrl
        }

    var lyricsAiBaseUrl by pref("lyrics_ai_base_url", "https://openrouter.ai/api/v1/chat/completions")
    var lyricsAiModel by pref("lyrics_ai_model", AiProviderPresets.DEFAULT_LYRICS_AI_MODEL)
    var lyricsAiTargetLanguage by pref("lyrics_ai_target_language", "device")
    var lyricsAiTranslationMode by pref("lyrics_ai_translation_mode", "Literal")
    var lyricsAiActivationMode by pref("lyrics_ai_activation_mode", "Automatic")
    var lyricsAiSystemPrompt by pref("lyrics_ai_system_prompt", "")
    var lyricsDeepLApiKey by pref("lyrics_deepl_api_key", "")
    var lyricsDeepLFormality by pref("lyrics_deepl_formality", "default")

    // ---- Romanization ----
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

    /**
     * Once: the choices made in Sonder's earlier translator (prefs `cover_glow`, `tr_*`) carried
     * over to Metrolist's, so updating doesn't lose a provider, key or language.
     */
    private fun migrateSonderTranslation(context: Context) {
        // Sonder's own global lyrics timing becomes Metrolist's "timing for every song".
        context.applicationContext.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
            .getInt("lyrics_offset_ms", 0).takeIf { it != 0 }?.let { globalLyricsOffsetMs = it }
        val old = context.applicationContext.getSharedPreferences("cover_glow", Context.MODE_PRIVATE)
        if (!old.contains("tr_provider") && !old.contains("tr_show")) return
        val provider = when (old.getString("tr_provider", "GOOGLE")) {
            "OPENROUTER" -> "OpenRouter"
            "OPENAI" -> "OpenAI"
            "GEMINI" -> "Gemini"
            "CLAUDE" -> "Anthropic"
            "MISTRAL" -> "Mistral"
            "XAI" -> "XAi"
            "DEEPL" -> "DeepL"
            "CUSTOM" -> "OpenAI-compatible"
            else -> "Google Translate"
        }
        val show = old.getBoolean("tr_show", false)
        lyricsAiTranslationEnabled = show
        lyricsShowTranslations = show
        lyricsAiProvider = provider
        AiProviderPresets.find(provider)?.endpoint?.let { lyricsAiBaseUrl = it }
        old.getString("tr_base_url", "")?.takeIf { it.isNotBlank() }?.let { lyricsAiBaseUrl = it }
        old.getString("tr_api_key", "")?.takeIf { it.isNotBlank() }?.let { setLyricsAiApiKey(provider, it) }
        old.getString("tr_model", "")?.takeIf { it.isNotBlank() }?.let { lyricsAiModel = it }
        old.getString("tr_deepl_key", "")?.takeIf { it.isNotBlank() }?.let { lyricsDeepLApiKey = it }
        lyricsDeepLFormality = old.getString("tr_deepl_formality", "default") ?: "default"
        old.getString("tr_system_prompt", "")?.takeIf { it.isNotBlank() }?.let { lyricsAiSystemPrompt = it }
        lyricsAiTranslationMode = when (old.getString("tr_mode", "TRANSLATED")) {
            "ROMANIZED" -> "Romanized"
            "TRANSCRIBED" -> "Transcribed"
            else -> "Literal"
        }
        // Sonder kept the language with the app's settings (`bitchord_settings`), blank = device.
        context.applicationContext.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
            .getString("translation_language", "")?.takeIf { it.isNotBlank() }?.let { lyricsAiTargetLanguage = it }
    }

    /** Back to Metrolist's defaults, for "Reset lyrics settings". */
    fun resetLyrics() = all.forEach { it.reset() }

    companion object {
        val shared = Settings()

        fun init(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences("metrolist_lyrics", Context.MODE_PRIVATE)
            shared.prefs = prefs
            if (!prefs.getBoolean("migrated_sonder_translation", false)) {
                shared.migrateSonderTranslation(context)
                prefs.edit().putBoolean("migrated_sonder_translation", true).apply()
            }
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

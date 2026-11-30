package com.sonder.backend.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.settings.Settings
import com.sonder.backend.lyrics.LyricsSource
import com.metrolist.shared.settings.ThemeMode as MetroThemeMode

/**
 * One setting as the Cover Glow screens read it: `.value`, or
 * `collectAsStateWithLifecycle()` in a composable. Metrolist's [Settings] are
 * snapshot state already, so reading through [derivedStateOf] recomposes
 * exactly when Metrolist's value changes — from this app or from Metrolist's
 * own services.
 */
class Pref<T>(private val read: () -> T, private val write: (T) -> Unit) {
    val value: T get() = read()

    fun set(value: T) = write(value)

    @Composable
    fun collectAsStateWithLifecycle(): State<T> = remember(this) { derivedStateOf(read) }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * The settings the Cover Glow screens use, kept where Metrolist keeps them
 * wherever Metrolist has the setting, so Metrolist's playback and lyrics code
 * honours them. The few that are Sonder's alone (onboarding, motion) live in
 * Sonder's own preferences file.
 */
object AppSettings {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences("sonder", Context.MODE_PRIVATE)
    }

    private fun local(key: String, default: Boolean): Pref<Boolean> {
        var state by mutableStateOf<Boolean?>(null)
        return Pref(
            read = { state ?: (prefs?.getBoolean(key, default) ?: default).also { state = it } },
            write = { v -> state = v; prefs?.edit()?.putBoolean(key, v)?.apply() },
        )
    }

    val onboardingComplete = local("onboarding_complete", false)

    fun setOnboardingComplete() = onboardingComplete.set(true)

    val reduceAnimation = local("reduce_animation", false)

    fun setReduceAnimation(value: Boolean) = reduceAnimation.set(value)

    val lowMemoryMode = local("low_memory_mode", false)

    fun setLowMemoryMode(value: Boolean) = lowMemoryMode.set(value)

    /** Whether the player shows lyrics at all; Sonder's switch, over Metrolist's lyrics. */
    val syncedLyrics = local("lyrics_enabled", true)

    val themeMode = Pref(
        read = {
            when (Settings.shared.themeMode) {
                MetroThemeMode.LIGHT -> ThemeMode.LIGHT
                MetroThemeMode.DARK, MetroThemeMode.PURE_BLACK -> ThemeMode.DARK
                MetroThemeMode.AUTO -> ThemeMode.SYSTEM
            }
        },
        write = { mode ->
            Settings.shared.themeMode = when (mode) {
                ThemeMode.LIGHT -> MetroThemeMode.LIGHT
                ThemeMode.DARK -> MetroThemeMode.DARK
                ThemeMode.SYSTEM -> MetroThemeMode.AUTO
            }
        },
    )

    fun setThemeMode(mode: ThemeMode) = themeMode.set(mode)

    val shuffleEnabled = Pref({ Settings.shared.shuffleEnabled }, { Settings.shared.shuffleEnabled = it })

    val autoplay = Pref({ Settings.shared.autoLoadMore }, { Settings.shared.autoLoadMore = it })

    val playbackSpeed = Pref({ Settings.shared.playbackSpeed }, { Settings.shared.playbackSpeed = it })

    fun setPlaybackSpeed(speed: Float) = playbackSpeed.set(speed)

    val lyricsOffsetMs = Pref({ Settings.shared.globalLyricsOffsetMs }, { Settings.shared.globalLyricsOffsetMs = it })

    fun setLyricsOffsetMs(ms: Int) = lyricsOffsetMs.set(ms)

    fun setSyncedLyrics(value: Boolean) = syncedLyrics.set(value)

    fun setAutoplay(value: Boolean) = autoplay.set(value)

    val prioritizeSyllableSync = Pref({ Settings.shared.preferWordSyncedLyrics }, { Settings.shared.preferWordSyncedLyrics = it })

    fun setPrioritizeSyllableSync(value: Boolean) = prioritizeSyllableSync.set(value)

    const val MIN_LYRICS_OFFSET_MS = -5_000
    const val MAX_LYRICS_OFFSET_MS = 5_000

    /** "device" in Metrolist means the phone's own language, which Sonder shows as blank. */
    val translationLanguage = Pref(
        read = { Settings.shared.lyricsAiTargetLanguage.takeUnless { it == "device" }.orEmpty() },
        write = { Settings.shared.lyricsAiTargetLanguage = it.ifBlank { "device" } },
    )

    fun setTranslationLanguage(tag: String) = translationLanguage.set(tag)

    val lyricsSourceOrder = Pref(
        read = {
            LyricsProvider.parseUserOrderFromStoredCsv(Settings.shared.lyricsProviderOrder)
                .mapNotNull(LyricsSource::of)
                .let(LyricsSource::ordered)
        },
        write = { list -> Settings.shared.lyricsProviderOrder = list.mapNotNull { it.provider?.name }.joinToString(",") },
    )

    fun setLyricsSourceOrder(order: List<LyricsSource>) = lyricsSourceOrder.set(order)

    val lyricsSources = Pref(
        read = {
            LyricsProvider.parseEnabledFromStoredCsv(Settings.shared.lyricsEnabledProviders)
                .mapNotNull(LyricsSource::of).toSet()
        },
        write = { set -> Settings.shared.lyricsEnabledProviders = set.mapNotNull { it.provider?.name }.joinToString(",").ifEmpty { "NONE" } },
    )

    fun setLyricsSources(sources: Set<LyricsSource>) = lyricsSources.set(sources)
}

/*
 * The player's lyrics, drawn by Metrolist's own LyricsView
 * (https://github.com/metrolistgroup/metrolist, GPL-3.0) and fed by Metrolist's PlayerViewModel:
 * its providers, word timing, agents and background vocals, translation, romanization, music
 * video retiming, animation styles, progressive blur and selection sharing. Sonder supplies the
 * Cover Glow surroundings and colours.
 */
package com.sonder.ui.glow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.cancel
import com.metrolist.shared.generated.resources.lyrics_share_limit
import com.metrolist.shared.generated.resources.lyrics_share_selected_count
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.ui.components.lyrics.LyricsSelectionBarState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.ai_translation_failed
import com.metrolist.shared.generated.resources.ai_translation_failed_busy
import com.metrolist.shared.generated.resources.ai_translation_failed_credit
import com.metrolist.shared.generated.resources.ai_translation_failed_daily
import com.metrolist.shared.generated.resources.ai_translation_failed_empty
import com.metrolist.shared.generated.resources.ai_translation_failed_incomplete
import com.metrolist.shared.generated.resources.ai_translation_failed_invalid
import com.metrolist.shared.generated.resources.ai_translation_failed_key
import com.metrolist.shared.generated.resources.ai_translation_failed_minute
import com.metrolist.shared.generated.resources.ai_translation_failed_model
import com.metrolist.shared.generated.resources.ai_translation_failed_network
import com.metrolist.shared.generated.resources.ai_translation_failed_privacy
import com.metrolist.shared.generated.resources.ai_translation_failed_rate
import com.metrolist.shared.api.lyrics.LyricsTranslationFailure
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import com.metrolist.shared.generated.resources.local
import com.metrolist.shared.generated.resources.lyrics_auto_scroll_btn
import com.metrolist.shared.generated.resources.lyrics_not_found
import com.metrolist.shared.generated.resources.lyrics_provided_by
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.lyricsCuratorUrl
import com.metrolist.shared.model.lyricsProviderUrl
import com.metrolist.shared.repository.isLocalLyricsProvider
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.components.lyrics.LyricsView
import com.metrolist.shared.viewmodels.PlayerViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Metrolist's player view model, which owns the lyrics for whatever is playing. */
@Composable
fun rememberPlayerViewModel(): PlayerViewModel = koinInject()

/**
 * Asks for the current song's lyrics the way Metrolist's player does: once per song, and again
 * when the provider settings change. Only once [wanted], so launch doesn't race Home for the network.
 */
@Composable
fun MetroLyricsLoader(wanted: Boolean) {
    val pvm = rememberPlayerViewModel()
    val ui by pvm.uiState.collectAsStateWithLifecycle()
    val song = ui.currentSong
    LaunchedEffect(
        song?.id,
        wanted,
        Settings.shared.lyricsProviderOrder,
        Settings.shared.lyricsEnabledProviders,
        Settings.shared.lyricsYoutubeCaptionsEnabled,
        Settings.shared.preferWordSyncedLyrics,
    ) {
        if (wanted && song != null) pvm.loadLyrics(song)
    }
    // Translation failures arrive once each; show them as a toast.
    val g = LocalGlow.current
    LaunchedEffect(pvm) {
        pvm.lyricsTranslationFailures.collect { failure ->
            g.notify(getString(failure.messageResource()), actionLabel = "Settings") {
                g.playerOpen = false
                g.push(Route.MetroSettings(SettingsPageId.LYRICS_AI_TRANSLATION))
            }
        }
    }
}

/** Metrolist's message for each way a translation can fail. */
private fun LyricsTranslationFailure.messageResource(): StringResource = when (this) {
    LyricsTranslationFailure.DATA_POLICY -> Res.string.ai_translation_failed_privacy
    LyricsTranslationFailure.AUTHENTICATION -> Res.string.ai_translation_failed_key
    LyricsTranslationFailure.CREDIT_LIMIT -> Res.string.ai_translation_failed_credit
    LyricsTranslationFailure.RATE_LIMIT -> Res.string.ai_translation_failed_rate
    LyricsTranslationFailure.FREE_DAILY_LIMIT -> Res.string.ai_translation_failed_daily
    LyricsTranslationFailure.FREE_MINUTE_LIMIT -> Res.string.ai_translation_failed_minute
    LyricsTranslationFailure.MODEL_BUSY -> Res.string.ai_translation_failed_busy
    LyricsTranslationFailure.MODEL_UNAVAILABLE -> Res.string.ai_translation_failed_model
    LyricsTranslationFailure.NETWORK, LyricsTranslationFailure.TIMEOUT -> Res.string.ai_translation_failed_network
    LyricsTranslationFailure.EMPTY_RESPONSE -> Res.string.ai_translation_failed_empty
    LyricsTranslationFailure.INVALID_RESPONSE -> Res.string.ai_translation_failed_invalid
    LyricsTranslationFailure.INCOMPLETE_RESPONSE -> Res.string.ai_translation_failed_incomplete
    LyricsTranslationFailure.REQUEST_FAILED -> Res.string.ai_translation_failed
}

/** How the lyrics are timed, for the player's title: word by word, line by line or plain. */
fun lyricsTimingLabel(lines: List<LyricsEntry>): String = when {
    lines.isEmpty() -> ""
    lines.any { !it.words.isNullOrEmpty() && it.words.orEmpty().none { w -> w.isLineTimed } } -> "Word by word"
    lines.any { it.time > 0 } -> "Synced"
    else -> "Plain text"
}

/** Whether the shown lyrics carry translations at all, from the provider or from AI. */
fun hasTranslations(lines: List<LyricsEntry>): Boolean =
    lines.any { !it.translatedText.isNullOrBlank() || !it.backgroundTranslatedText.isNullOrBlank() }

/**
 * The translate button's action, in Metrolist's terms: show or hide translations the lyrics
 * already have; otherwise translate this song with the AI translation set up in settings.
 */
fun toggleLyricsTranslation(g: GlowState, pvm: PlayerViewModel) {
    val ui = pvm.uiState.value
    when {
        hasTranslations(ui.lyrics) -> Settings.shared.lyricsShowTranslations = !Settings.shared.lyricsShowTranslations
        Settings.shared.lyricsAiTranslationEnabled -> {
            Settings.shared.lyricsShowTranslations = true
            pvm.setManualLyricsTranslation(!ui.manualAiTranslationEnabled)
        }
        else -> {
            g.notify("Set up translation to translate lyrics", actionLabel = "Set up") {
                g.playerOpen = false
                g.push(Route.MetroSettings(SettingsPageId.LYRICS_AI_TRANSLATION))
            }
        }
    }
}

/** Whether translations are on screen now: the translate button's lit state. */
fun translationsShowing(pvm: PlayerViewModel): Boolean {
    val ui = pvm.uiState.value
    return Settings.shared.lyricsShowTranslations && (hasTranslations(ui.lyrics) || ui.manualAiTranslationEnabled)
}

@Composable
fun MetroLyricsPane(modifier: Modifier = Modifier) {
    val g = LocalGlow.current
    val c = Glow.colors
    val pvm = rememberPlayerViewModel()
    val ui by pvm.uiState.collectAsStateWithLifecycle()
    val speed by pvm.playbackSpeed.collectAsStateWithLifecycle()
    val keepOn by GlowPrefs.lyricsKeepScreenOn.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(view, keepOn) {
        val was = view.keepScreenOn
        if (keepOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = was }
    }
    DisposableEffect(pvm) {
        pvm.setLyricsVisible(true)
        onDispose { pvm.setLyricsVisible(false) }
    }
    val provider = ui.lyricsProvider
    val displayedProvider = if (isLocalLyricsProvider(provider)) stringResource(Res.string.local) else provider
    val providedBy = displayedProvider?.let { stringResource(Res.string.lyrics_provided_by, it) }
    // LyricsView takes its accents (the translation shimmer, the selection) from the Material
    // theme; give it the Glow text colour so nothing Material-blue shows through.
    // LyricsView takes the sung line's colour from primaryFixed (or its pair), which is Metrolist's
    // tonal palette, so the Glow text colour goes in those slots too.
    val scheme = MaterialTheme.colorScheme.copy(
        primary = c.text,
        onPrimary = c.base,
        secondary = c.textSecondary,
        primaryFixed = c.text,
        onPrimaryFixed = c.text,
        onPrimaryFixedVariant = c.text,
    )
    MaterialTheme(colorScheme = scheme) {
        Box(modifier.fillMaxSize()) {
            LyricsView(
                noLyricsText = stringResource(Res.string.lyrics_not_found),
                translationProgress = ui.lyricsTranslationProgress,
                autoScrollText = stringResource(Res.string.lyrics_auto_scroll_btn),
                onShareSelection = { text -> g.shareUrl(ui.currentSong?.title.orEmpty(), text) },
                lyricsProvidedBy = { name -> providedBy?.takeIf { name == displayedProvider } ?: name },
                lyrics = ui.lyrics,
                songwriters = ui.lyricsSongwriters,
                agents = ui.lyricsAgents,
                provider = displayedProvider,
                providerUrl = lyricsProviderUrl(provider, ui.lyricsMeta?.sourceId, ui.lyricsMeta?.lyricSource),
                lyricsMeta = ui.lyricsMeta,
                lyricsCuratorUrl = lyricsCuratorUrl(provider, ui.lyricsMeta?.lyricsCuratorId, ui.lyricsMeta?.lyricSource),
                currentPositionFlow = pvm.currentPosition,
                positionReader = pvm::currentPositionMs,
                playbackSpeed = speed,
                timingOffsetMs = ui.lyricsOffsetMs,
                lyricsRetimed = ui.mvLyricsRetimed,
                isPlaying = ui.isPlaying,
                isVisible = true,
                onSeek = { ms, _ -> if (!g.actions.refusedByHost()) g.controller?.seekTo(ms) },
                isLoading = ui.isLyricsLoading,
                textColor = c.text,
                songId = ui.currentSong?.id,
                isCasting = g.controller?.connection?.castState?.value?.isConnected == true,
                // The Cover Glow is a moving, artwork-coloured background like Metrolist's liquid
                // one, so the lighter blend works on it when it's turned on in settings.
                isLiquidBackground = true,
                autoScrollButton = { resume ->
                    PillButton(stringResource(Res.string.lyrics_auto_scroll_btn), primary = false, icon = Icons.Rounded.Sync, height = 44.dp, onClick = resume)
                },
                selectionBar = { bar -> LyricsSelectionBar(bar) },
                loadingIndicator = { CircularProgressIndicator(Modifier.size(24.dp), color = c.text, strokeWidth = 2.5.dp) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The bar shown while picking lines to share, in Glow's style. */
@Composable
private fun LyricsSelectionBar(bar: LyricsSelectionBarState) {
    val c = Glow.colors
    Column(
        Modifier
            .padding(12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.glassStrong)
            .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
    ) {
        if (bar.limitReached) {
            Text(stringResource(Res.string.lyrics_share_limit, bar.limit), style = GlowType.secondary, color = c.danger)
            Spacer(Modifier.height(6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.lyrics_share_selected_count, bar.selectedCount, bar.limit),
                style = GlowType.body,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
            TextAction(stringResource(Res.string.cancel), Modifier.padding(horizontal = 10.dp), onClick = bar.onCancel)
            PillButton(stringResource(Res.string.share), height = 40.dp, enabled = bar.selectedCount > 0, onClick = bar.onShare)
        }
    }
}

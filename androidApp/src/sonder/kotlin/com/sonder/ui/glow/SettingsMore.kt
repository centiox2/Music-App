package com.sonder.ui.glow

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import com.sonder.backend.data.PlayHistory
import com.sonder.backend.lyrics.TRANSLATION_LANGUAGES
import com.sonder.backend.lyrics.translationLanguageName
import com.sonder.backend.settings.AppSettings
import com.sonder.ui.glow.lyrics.TranslationMode
import com.sonder.ui.glow.lyrics.TranslationPrefs
import com.sonder.ui.glow.lyrics.TranslationProvider
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// ---- Lyrics translation ----

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslationSettingsScreen() {
    val c = Glow.colors
    val show by TranslationPrefs.showTranslation.collectAsStateWithLifecycle()
    val provider by TranslationPrefs.provider.collectAsStateWithLifecycle()
    val mode by TranslationPrefs.mode.collectAsStateWithLifecycle()
    val apiKey by TranslationPrefs.apiKey.collectAsStateWithLifecycle()
    val model by TranslationPrefs.model.collectAsStateWithLifecycle()
    val baseUrl by TranslationPrefs.baseUrl.collectAsStateWithLifecycle()
    val deeplKey by TranslationPrefs.deeplKey.collectAsStateWithLifecycle()
    val formality by TranslationPrefs.deeplFormality.collectAsStateWithLifecycle()
    val prompt by TranslationPrefs.systemPrompt.collectAsStateWithLifecycle()
    val language by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    var pickLanguage by remember { mutableStateOf(false) }
    var pickProvider by remember { mutableStateOf(false) }
    val languageLabel = if (language.isBlank()) "App language (${Locale.getDefault().displayLanguage})" else translationLanguageName(language, Locale.getDefault())

    SettingsPage("Lyrics translation") {
        Text(
            "Shows a translation under every lyric line. Tap the translate button on the lyrics screen to turn it on or off.",
            style = GlowType.bodyRegular.copy(fontSize = 16.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Translate lyrics", show, TranslationPrefs::setShowTranslation, subtitle = "Translate each song's lyrics as they load")
            CardDivider()
            SettingRow("Translate into", icon = Icons.Rounded.Language, subtitle = languageLabel, chevron = true) { pickLanguage = true }
        }
        GroupLabel("Show")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            val modes = TranslationMode.entries.filter { provider.isAi || it != TranslationMode.TRANSCRIBED }
            modes.forEachIndexed { i, m ->
                SettingRow(m.label, subtitle = m.detail, onClick = { TranslationPrefs.setMode(m) }, trailing = { GlowRadio(mode == m) })
                if (i < modes.lastIndex) CardDivider()
            }
        }
        GroupLabel("Provider")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow(provider.label, subtitle = provider.keyHelp, value = "Change", chevron = true) { pickProvider = true }
        }
        when {
            provider == TranslationProvider.DEEPL -> {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    GlowTextField(deeplKey, TranslationPrefs::setDeeplKey, label = "DeepL API key", password = true, placeholder = "Keys ending in :fx use the free API")
                    Spacer(Modifier.height(14.dp))
                    Text("Formality", style = GlowType.label, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("default" to "Default", "prefer_more" to "More formal", "prefer_less" to "Less formal").forEach { (v, label) ->
                            GlowChip(label, formality == v, pill = true) { TranslationPrefs.setDeeplFormality(v) }
                        }
                    }
                }
            }
            provider.isAi -> {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    GlowTextField(apiKey, TranslationPrefs::setApiKey, label = "${provider.label} API key", password = true)
                    if (provider == TranslationProvider.CUSTOM) {
                        Spacer(Modifier.height(12.dp))
                        GlowTextField(baseUrl, TranslationPrefs::setBaseUrl, label = "Endpoint URL", placeholder = "https://…/v1/chat/completions")
                    }
                    Spacer(Modifier.height(12.dp))
                    GlowTextField(model, TranslationPrefs::setModel, label = "Model", placeholder = provider.models.firstOrNull() ?: "Model name")
                    if (provider.models.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            provider.models.forEach { m -> GlowChip(m, model == m, pill = true) { TranslationPrefs.setModel(m) } }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    GlowTextField(
                        prompt,
                        TranslationPrefs::setSystemPrompt,
                        label = "Custom instructions (optional)",
                        placeholder = "Replaces the default system prompt. {lineCount} becomes the number of lines.",
                        singleLine = false,
                        minHeight = 96.dp,
                    )
                }
            }
            else -> Text(
                "Google Translate works without an account. For more natural, singable translations or transcription, choose an AI provider and add your own key.",
                style = GlowType.secondary,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }
        Text(
            "Translations are kept on this phone, so a song is only translated once per language.",
            style = GlowType.secondary,
            color = c.textTertiary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
        )
    }

    if (pickProvider) {
        GlowSheet({ pickProvider = false }) {
            Text("Translation provider", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            TranslationProvider.entries.forEach { p ->
                SettingRow(p.label, subtitle = p.keyHelp, onClick = { TranslationPrefs.setProvider(p); pickProvider = false }, trailing = { GlowRadio(provider == p) })
            }
        }
    }
    if (pickLanguage) {
        GlowSheet({ pickLanguage = false }) {
            Text("Translate into", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            var query by remember { mutableStateOf("") }
            SearchField(query, { query = it }, "Search languages", Modifier.fillMaxWidth(), height = 42.dp)
            Spacer(Modifier.height(8.dp))
            val all = remember { TRANSLATION_LANGUAGES.map { it.code to translationLanguageName(it.code, Locale.getDefault()) } }
            val shown = all.filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (query.isBlank()) {
                    item {
                        SettingRow("App language", subtitle = Locale.getDefault().displayLanguage, onClick = {
                            AppSettings.setTranslationLanguage("")
                            pickLanguage = false
                        }, trailing = { GlowRadio(language.isBlank()) })
                    }
                }
                items(shown, key = { it.first }) { (code, name) ->
                    SettingRow(name, onClick = {
                        AppSettings.setTranslationLanguage(code)
                        pickLanguage = false
                    }, trailing = { GlowRadio(language.equals(code, true)) })
                }
            }
        }
    }
}

// ---- Lyrics display ----

@Composable
fun LyricsDisplaySection() {
    val c = Glow.colors
    val g = LocalGlow.current
    val size by GlowPrefs.lyricsTextSize.collectAsStateWithLifecycle()
    val keepOn by GlowPrefs.lyricsKeepScreenOn.collectAsStateWithLifecycle()
    val show by TranslationPrefs.showTranslation.collectAsStateWithLifecycle()
    val provider by TranslationPrefs.provider.collectAsStateWithLifecycle()
    GroupLabel("Display")
    GlassCard(Modifier.padding(horizontal = 20.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Text size", style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
                Text("${size.roundToInt()}", style = GlowType.body, color = c.textSecondary)
            }
            GlowSlider(
                value = size,
                onValueChange = { GlowPrefs.setLyricsTextSize(it.roundToInt().toFloat()) },
                valueRange = 20f..40f,
            )
            Text(
                "Lyrics",
                style = GlowType.lyric.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp),
                color = c.text,
            )
        }
        CardDivider()
        SwitchRow("Keep screen on", keepOn, GlowPrefs::setLyricsKeepScreenOn, subtitle = "While lyrics are open")
        CardDivider()
        SettingRow("Translation", value = if (show) provider.label else "Off", chevron = true) { g.push(Route.SettingsTranslation) }
    }
}

// ---- Performance and memory ----

@Composable
fun PerformanceSettingsScreen() {
    val context = LocalContext.current
    val c = Glow.colors
    val P = com.sonder.backend.data.PerformanceProfile
    val lowMemory by AppSettings.lowMemoryMode.collectAsStateWithLifecycle()
    val background by P.animatedBackground.collectAsStateWithLifecycle()
    val wordLyrics by P.wordLyrics.collectAsStateWithLifecycle()
    val lyricsBlur by P.lyricsBlur.collectAsStateWithLifecycle()
    val fade by P.imageFade.collectAsStateWithLifecycle()
    val shadows by P.coverShadows.collectAsStateWithLifecycle()
    val motion by P.motion.collectAsStateWithLifecycle()
    val hd by P.hdThumbnails.collectAsStateWithLifecycle()
    val log by P.diagnosticLog.collectAsStateWithLifecycle()
    val reduceMotion by AppSettings.reduceAnimation.collectAsStateWithLifecycle()

    SettingsPage("Performance") {
        Text(
            if (P.isTv) "This is a TV: the heavy effects started off. Turn on any your TV copes with."
            else "Each switch below costs frames or memory. Turn off the ones a slow device struggles with.",
            style = GlowType.secondary,
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Use TV settings", Modifier.weight(1f), height = 44.dp) { P.applyLight() }
            PillButton("Turn all on", Modifier.weight(1f), primary = false, height = 44.dp) { P.applyFull() }
        }

        GroupLabel("Graphics")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Moving player background", background, P::setAnimatedBackground,
                subtitle = "The blurred, turning cover behind the player. Off: a still glow in its colours")
            CardDivider()
            SwitchRow("Cover shadows", shadows, P::setCoverShadows,
                subtitle = "Soft shadows under large covers")
            CardDivider()
            SwitchRow("Image fade-in", fade, P::setImageFade,
                subtitle = "Covers fade in as they load. Off: less redrawing while scrolling")
            CardDivider()
            SwitchRow("Animations", motion && !reduceMotion, { on ->
                P.setMotion(on)
                if (on && reduceMotion) AppSettings.setReduceAnimation(false)
            }, subtitle = "Pages cascading in, buttons bouncing, colours blending between songs")
            CardDivider()
            SwitchRow("HD video thumbnails", hd, P::setHdThumbnails,
                subtitle = "Full-size video frames in lists too. Off: smaller frames in rows")
        }

        GroupLabel("Lyrics")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Word-by-word lyrics", wordLyrics, P::setWordLyrics,
                subtitle = "Words light up as they're sung. Off: the whole line lights at once")
            CardDivider()
            SwitchRow("Blur other lines", lyricsBlur, P::setLyricsBlur,
                subtitle = "Lines before and after the one being sung are softly blurred")
        }

        GroupLabel("Memory")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow(
                "Low-memory mode",
                lowMemory,
                onCheckedChange = { value ->
                    AppSettings.setLowMemoryMode(value)
                    if (value) runCatching { SingletonImageLoader.get(context).memoryCache?.clear() }
                },
                subtitle = "Smaller picture memory. For TVs with 1–2 GB of RAM. Applies fully after reopening Sonder",
            )
            CardDivider()
            SwitchRow("Diagnostic log", log, P::setDiagnosticLog,
                subtitle = "Keeps Settings → Logs filled. Crash reports are kept either way. Applies after reopening Sonder")
        }
        Spacer(Modifier.height(24.dp))
    }
}


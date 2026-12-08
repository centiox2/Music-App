/*
 * Lyrics translation, after Metrolist's AI translation settings
 * (https://github.com/metrolistgroup/metrolist, GPL-3.0): the same providers, activation, modes,
 * target language, keys, endpoint, model list and instructions, in Sonder's design.
 */
package com.music.bitchord.ui.glow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.shared.api.lyrics.AiModelCatalog
import com.metrolist.shared.api.lyrics.AiModelInfo
import com.metrolist.shared.api.lyrics.AiProviderGroup
import com.metrolist.shared.api.lyrics.AiProviderPresets
import com.metrolist.shared.repository.SonderLyricsRepository
import com.metrolist.shared.settings.Settings
import java.util.Locale

private val MODES = listOf(
    "Literal" to "Translation" to "Translates the meaning into your language",
    "Transcribed" to "Transcription" to "Writes how the words sound in your language's script (AI only)",
    "Romanized" to "Romanization" to "Writes the original words in Latin letters",
)

private val catalog by lazy { AiModelCatalog(SonderLyricsRepository.http) }

/** Languages for "Translate into", from the phone's own list, named in the phone's language. */
private fun translationLanguages(): List<Pair<String, String>> =
    Locale.getAvailableLocales()
        .map { it.language }
        .filter { it.length == 2 }
        .distinct()
        .map { it to Locale(it).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { c -> c.titlecase(Locale.getDefault()) } }
        .sortedBy { it.second }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TranslationSettingsScreen() {
    val c = Glow.colors
    val s = Settings.shared
    val preset = AiProviderPresets.find(s.lyricsAiProvider)
    val isAi = preset?.isAi == true
    var pickLanguage by remember { mutableStateOf(false) }
    var pickProvider by remember { mutableStateOf(false) }
    val languageLabel = if (s.lyricsAiTargetLanguage == "device" || s.lyricsAiTargetLanguage.isBlank()) {
        "Phone's language (${androidx.compose.ui.platform.LocalConfiguration.current.locales[0].displayLanguage})"
    } else {
        Locale(s.lyricsAiTargetLanguage).getDisplayLanguage(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    }

    SettingsPage("Lyrics translation") {
        Text(
            "Shows a translation under each line. The translate button on the lyrics screen shows or hides it.",
            style = GlowType.bodyRegular.copy(fontSize = 15.sp),
            color = c.textSecondary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Translate lyrics", s.lyricsAiTranslationEnabled, { s.lyricsAiTranslationEnabled = it }, icon = Icons.Rounded.Translate)
            CardDivider(start = 58.dp)
            SwitchRow("Show translations", s.lyricsShowTranslations, { s.lyricsShowTranslations = it }, icon = Icons.Rounded.Translate, subtitle = "Under each line, when the song has them")
            CardDivider(start = 58.dp)
            SettingRow("Translate into", icon = Icons.Rounded.Language, subtitle = languageLabel, chevron = true) { pickLanguage = true }
        }

        GroupLabel("When")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow("Automatically", subtitle = "Detect the language, then translate only what needs it", onClick = { s.lyricsAiActivationMode = "Automatic" }, trailing = { GlowRadio(s.lyricsAiActivationMode == "Automatic") })
            CardDivider()
            SettingRow("Only when I ask", subtitle = "Use the lyrics menu's switch, song by song", onClick = { s.lyricsAiActivationMode = "Manual" }, trailing = { GlowRadio(s.lyricsAiActivationMode == "Manual") })
        }

        GroupLabel("Show")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            val modes = MODES.filter { isAi || it.first.first != "Transcribed" }
            modes.forEachIndexed { i, (pair, detail) ->
                val (key, label) = pair
                SettingRow(label, subtitle = detail, onClick = { s.lyricsAiTranslationMode = key }, trailing = { GlowRadio(s.lyricsAiTranslationMode == key) })
                if (i < modes.lastIndex) CardDivider()
            }
        }

        GroupLabel("Provider")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SettingRow(
                s.lyricsAiProvider,
                icon = Icons.Rounded.SmartToy,
                subtitle = when {
                    s.lyricsAiProvider == "Google Translate" || s.lyricsAiProvider == "DeepL (keyless)" -> "Free, no key needed"
                    s.lyricsAiProvider == "DeepL" -> "Needs a DeepL API key"
                    preset?.keyless == true -> "Free models work without a key"
                    else -> "Needs an API key"
                },
                value = "Change",
                chevron = true,
            ) { pickProvider = true }
        }
        when {
            s.lyricsAiProvider == "DeepL" -> Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                GlowTextField(s.lyricsDeepLApiKey, { s.lyricsDeepLApiKey = it.trim() }, label = "DeepL API key", password = true, placeholder = "Keys ending in :fx use the free API")
                Spacer(Modifier.height(14.dp))
                Text("Formality", style = GlowType.label, color = c.textSecondary)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("default" to "Default", "prefer_more" to "More formal", "prefer_less" to "Less formal").forEach { (v, label) ->
                        GlowChip(label, s.lyricsDeepLFormality == v, pill = true) { s.lyricsDeepLFormality = v }
                    }
                }
            }
            isAi && preset != null -> AiProviderFields(preset)
        }
        Text(
            "Translations are kept on this phone, so a song is translated once per language and setup.",
            style = GlowType.secondary,
            color = c.textTertiary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
        )
    }

    if (pickProvider) {
        GlowSheet({ pickProvider = false }) {
            Text("Translation provider", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                val groups = listOf(
                    AiProviderGroup.SERVICE to "Translation services",
                    AiProviderGroup.GATEWAY to "AI gateways",
                    AiProviderGroup.DIRECT to "AI providers",
                    AiProviderGroup.CUSTOM to "Your own endpoint",
                )
                groups.forEach { (group, title) ->
                    item(key = group.name) { GroupLabel(title, Modifier.padding(start = 0.dp)) }
                    items(AiProviderPresets.all.filter { it.group == group }, key = { it.id }) { p ->
                        SettingRow(p.id, onClick = {
                            s.lyricsAiProvider = p.id
                            if (p.endpoint.isNotBlank()) s.lyricsAiBaseUrl = p.endpoint
                            if (p.defaultModel.isNotBlank()) s.lyricsAiModel = p.defaultModel
                            if (!p.isAi && s.lyricsAiTranslationMode == "Transcribed") s.lyricsAiTranslationMode = "Literal"
                            pickProvider = false
                        }, trailing = { GlowRadio(s.lyricsAiProvider == p.id) })
                    }
                }
            }
        }
    }
    if (pickLanguage) {
        GlowSheet({ pickLanguage = false }) {
            Text("Translate into", style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            var query by remember { mutableStateOf("") }
            SearchField(query, { query = it }, "Search languages", Modifier.fillMaxWidth(), height = 42.dp)
            Spacer(Modifier.height(8.dp))
            val all = remember { translationLanguages() }
            val shown = all.filter { query.isBlank() || it.second.contains(query, true) || it.first.contains(query, true) }
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                if (query.isBlank()) {
                    item {
                        SettingRow("Phone's language", subtitle = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].displayLanguage, onClick = {
                            s.lyricsAiTargetLanguage = "device"
                            pickLanguage = false
                        }, trailing = { GlowRadio(s.lyricsAiTargetLanguage == "device") })
                    }
                }
                items(shown, key = { it.first }) { (code, name) ->
                    SettingRow(name, onClick = {
                        s.lyricsAiTargetLanguage = code
                        pickLanguage = false
                    }, trailing = { GlowRadio(s.lyricsAiTargetLanguage.equals(code, true)) })
                }
            }
        }
    }
}

/** Key, endpoint, model and instructions for an AI provider, as Metrolist asks for them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiProviderFields(preset: com.metrolist.shared.api.lyrics.AiProviderPreset) {
    val s = Settings.shared
    val c = Glow.colors
    val (apiKey, baseUrl) = s.lyricsAiCredentials(preset.id)
    var models by remember(preset.id, apiKey, baseUrl) { mutableStateOf<List<AiModelInfo>>(emptyList()) }
    LaunchedEffect(preset.id, apiKey, baseUrl) {
        models = catalog.models(preset, apiKey, baseUrl).getOrDefault(emptyList())
    }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        GlowTextField(
            apiKey,
            { s.setLyricsAiApiKey(preset.id, it.trim()) },
            label = if (preset.keyless) "${preset.id} API key (optional)" else "${preset.id} API key",
            password = true,
        )
        if (preset.editableEndpoint || preset.group == AiProviderGroup.CUSTOM) {
            Spacer(Modifier.height(12.dp))
            GlowTextField(s.lyricsAiBaseUrl, { s.lyricsAiBaseUrl = it.trim() }, label = "Endpoint URL", placeholder = "https://…/v1/chat/completions")
        }
        Spacer(Modifier.height(12.dp))
        GlowTextField(s.lyricsAiModel, { s.lyricsAiModel = it.trim() }, label = "Model", placeholder = preset.defaultModel.ifBlank { "Model name" })
        if (models.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Available models", style = GlowType.label, color = c.textSecondary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                models.take(12).forEach { m ->
                    GlowChip(if (m.free) "${m.id} · free" else m.id, s.lyricsAiModel == m.id, pill = true) { s.lyricsAiModel = m.id }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlowTextField(
            s.lyricsAiSystemPrompt,
            { s.lyricsAiSystemPrompt = it },
            label = "Custom instructions (optional)",
            placeholder = "Replaces the default instructions. {lineCount} becomes the number of lines.",
            singleLine = false,
            minHeight = 96.dp,
        )
    }
}

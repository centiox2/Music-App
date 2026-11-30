package com.sonder.ui.glow

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.locale.AppLocale
import com.metrolist.android.locale.rememberAppLanguageChoices
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.android.ui.component.rememberMetroEqProfilePicker
import com.metrolist.android.ui.screens.applyPlaybackFloatSetting
import com.metrolist.android.ui.screens.settings.AndroidAboutScreen
import com.metrolist.android.ui.screens.settings.AndroidAutoScreen
import com.metrolist.android.ui.screens.settings.BackupRestoreScreen
import com.metrolist.android.ui.screens.settings.IntegrationsScreen
import com.metrolist.android.ui.screens.settings.StorageSettingsScreen
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.applyContentRegion
import com.metrolist.shared.state.contentCountryCodes
import com.metrolist.shared.ui.equalizer.MetroEqScreen
import com.metrolist.shared.ui.settings.SettingsChangeEffect
import com.metrolist.shared.ui.settings.SettingsChoice
import com.metrolist.shared.ui.settings.SettingsControl
import com.metrolist.shared.ui.settings.SettingsHostChoice
import com.metrolist.shared.ui.settings.SettingsItemRegistration
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.settings.SettingsPlatform
import com.metrolist.shared.ui.settings.SettingsUiRegistry
import com.metrolist.shared.ui.settings.SharedSettingsHost
import com.metrolist.shared.ui.settings.rememberMetrolistSettingsRegistry
import org.koin.compose.koinInject
import java.util.Locale
import com.metrolist.android.ui.screens.SettingsScreen as MetrolistSettingsScreen

/** Metrolist settings pages listed on Sonder's settings home. Its look and player-style pages don't apply to Cover Glow. */
internal val MetroSettingsShown = setOf(
    SettingsPageId.PLAYER,
    SettingsPageId.CONTENT,
    SettingsPageId.PRIVACY,
    SettingsPageId.STORAGE,
    SettingsPageId.BACKUP_RESTORE,
    SettingsPageId.ANDROID_AUTO,
)

/** Pages Metrolist draws itself; Sonder hosts them as they are. */
private val HostedPages = setOf(
    SettingsPageId.STORAGE,
    SettingsPageId.BACKUP_RESTORE,
    SettingsPageId.ABOUT,
    SettingsPageId.ANDROID_AUTO,
    SettingsPageId.EQUALIZER,
)

private val AvailablePages = setOf(
    SettingsPageId.LYRICS_SOURCES,
    SettingsPageId.LYRICS_AI_TRANSLATION,
    SettingsPageId.LYRICS_ROMANIZATION,
    SettingsPageId.HIDDEN_HOME_ITEMS,
    SettingsPageId.HIDDEN_LIBRARY_ITEMS,
    SettingsPageId.BLOCKED_ARTISTS,
    SettingsPageId.BLOCKED_SONGS,
    SettingsPageId.STORAGE,
    SettingsPageId.BACKUP_RESTORE,
    SettingsPageId.ABOUT,
    SettingsPageId.SUPPORTED_LINKS,
    SettingsPageId.ANDROID_AUTO,
    SettingsPageId.EQUALIZER,
)

/** Bumped after every change so registry entries that read plain values are rebuilt. */
private var settingsRevision by mutableIntStateOf(0)

/**
 * Metrolist's settings registry, built with the same host choices and side
 * effects as Metrolist's own settings screen, so a switch here does exactly
 * what it does there.
 */
@Composable
internal fun rememberMetroSettingsRegistry(): SettingsUiRegistry {
    val g = LocalGlow.current
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current ?: koinInject<PlayerConnection>()
    val configuration = LocalConfiguration.current
    val systemLocale = remember(configuration) { AppLocale.systemLocale(context) }
    val languageChoices = rememberAppLanguageChoices()
    val systemLabel = languageChoices.firstOrNull()?.label.orEmpty()
    val countryChoices = remember(systemLocale, systemLabel) {
        listOf(SettingsChoice(GlobalYouTube.SYSTEM, systemLabel)) +
            contentCountryCodes.asSequence()
                .map { code -> SettingsChoice(code, Locale.Builder().setRegion(code).build().getDisplayCountry(systemLocale).ifBlank { code }) }
                .sortedBy(SettingsChoice::label)
                .toList()
    }
    val deviceLanguage = remember(systemLocale) { systemLocale.getDisplayLanguage(systemLocale) }
    val targetChoices = remember(languageChoices, deviceLanguage) {
        listOf(SettingsChoice("device", deviceLanguage)) + languageChoices.drop(1)
    }
    val host = SharedSettingsHost(
        platform = SettingsPlatform.ANDROID,
        onClose = { g.pop() },
        availablePages = AvailablePages,
        externalPages = setOf(SettingsPageId.SUPPORTED_LINKS),
        hostChoices = mapOf(
            SettingsHostChoice.CONTENT_LANGUAGE to languageChoices,
            SettingsHostChoice.CONTENT_COUNTRY to countryChoices,
            SettingsHostChoice.APP_LANGUAGE to languageChoices,
            SettingsHostChoice.LYRICS_TARGET_LANGUAGE to targetChoices,
        ),
        onHostChoiceSelected = { choice, selected ->
            when (choice) {
                SettingsHostChoice.CONTENT_LANGUAGE -> Settings.shared.contentLanguage = selected
                SettingsHostChoice.CONTENT_COUNTRY -> Settings.shared.contentCountry = selected
                SettingsHostChoice.APP_LANGUAGE -> {
                    Settings.shared.appLanguage = selected
                    AppLocale.applySelection(context, selected)
                }
                SettingsHostChoice.LYRICS_TARGET_LANGUAGE -> Settings.shared.lyricsAiTargetLanguage = selected
                else -> Unit
            }
            if (choice == SettingsHostChoice.CONTENT_LANGUAGE || choice == SettingsHostChoice.CONTENT_COUNTRY) {
                GlobalYouTube.applyContentRegion(
                    contentCountry = Settings.shared.contentCountry,
                    contentLanguage = Settings.shared.contentLanguage,
                    systemLocale = systemLocale,
                )
                g.vm.loadHome()
            }
            settingsRevision++
        },
        onClearSearchHistory = { g.vm.clearSearchHistory() },
        onSwitchYouTubeChannel = {
            g.channelPickerAfterSignIn = false
            g.channelPickerOpen = true
        },
        onOpenPage = { page -> if (page == SettingsPageId.SUPPORTED_LINKS) openSupportedLinks(g) },
        onFloatSettingChanged = { effect, value -> applyPlaybackFloatSetting(connection, effect, value) },
        onSettingChanged = { effect, value ->
            when (effect) {
                SettingsChangeEffect.AUDIO -> connection.applyAudioPreferences()
                SettingsChangeEffect.VIDEO_PLAYBACK -> if (value == false) connection.setVideoMode(false)
                SettingsChangeEffect.AUTO_DOWNLOAD_ON_LIKE -> value?.let { Settings.shared.autoDownloadOnLike = it }
                SettingsChangeEffect.AUTO_DOWNLOAD_SAVED_COLLECTIONS -> value?.let { Settings.shared.autoDownloadSavedCollections = it }
                else -> Unit
            }
            settingsRevision++
        },
    )
    return rememberMetrolistSettingsRegistry(host, settingsRevision)
}

private fun openSupportedLinks(g: GlowState) {
    val context = g.context
    val packageUri = Uri.fromParts("package", context.packageName, null)
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri))
        add(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
    }
    for (intent in intents) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
}

/**
 * One page of Metrolist's settings in Cover Glow's style: its groups as glass
 * cards, switches, choices in a sheet, sliders and text fields. Pages Metrolist
 * draws by hand are shown as Metrolist draws them.
 */
@Composable
fun MetroSettingsScreen(pageId: SettingsPageId) {
    val g = LocalGlow.current
    when (pageId) {
        SettingsPageId.LYRICS_SOURCES -> return LyricsSourcesScreen()
        in HostedPages -> return HostedMetroPage(pageId)
        else -> Unit
    }
    val registry = rememberMetroSettingsRegistry()
    val page = registry[pageId]
    if (page == null || page.custom) {
        HostedMetroPage(pageId)
        return
    }
    val c = Glow.colors
    SettingsPage(page.title) {
        page.subtitle?.let {
            Text(it, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.textSecondary, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        page.groups.filter { it.items.isNotEmpty() }.forEach { group ->
            if (group.title.isNotBlank()) GroupLabel(group.title)
            group.description?.let {
                Text(it, style = GlowType.secondary, color = c.textSecondary, modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp))
            }
            GlassCard(Modifier.padding(horizontal = 20.dp).alpha(if (group.enabled) 1f else 0.45f)) {
                group.items.forEachIndexed { i, item ->
                    MetroSettingRow(item, enabled = group.enabled && item.enabled) { destination ->
                        if (destination == SettingsPageId.LYRICS_SOURCES) g.push(Route.SettingsLyrics) else g.push(Route.MetroSettings(destination))
                    }
                    if (i < group.items.lastIndex) CardDivider()
                }
            }
            group.footer?.let {
                Text(it, style = GlowType.secondary, color = c.textTertiary, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
            }
        }
    }
}

@Composable
private fun MetroSettingRow(item: SettingsItemRegistration, enabled: Boolean, onNavigate: (SettingsPageId) -> Unit) {
    val c = Glow.colors
    var choosing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val description = item.description ?: item.annotatedDescription?.text
    val rowModifier = if (enabled) Modifier else Modifier.alpha(0.45f)
    when (item.control) {
        SettingsControl.SWITCH, SettingsControl.MAIN_SWITCH -> SwitchRow(
            item.title,
            item.checked == true,
            { on -> if (enabled) item.onCheckedChange?.invoke(on).also { settingsRevision++ } },
            modifier = rowModifier,
            subtitle = description,
        )
        SettingsControl.CHOICE -> SettingRow(
            item.title,
            modifier = rowModifier,
            subtitle = description,
            value = item.choices.firstOrNull { it.id == item.selectedChoiceId }?.label ?: item.valueLabel,
            chevron = true,
            onClick = if (enabled) ({ choosing = true }) else null,
        )
        SettingsControl.SLIDER -> {
            val range = item.sliderRange ?: 0f..1f
            val value = (item.sliderValue ?: range.start).coerceIn(range)
            Column(rowModifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, style = GlowType.bodyRegular.copy(fontSize = 16.sp), color = c.text, modifier = Modifier.weight(1f))
                    item.sliderValueFormatter?.let { Text(it(value), style = GlowType.body, color = c.textSecondary) }
                }
                description?.let { Text(it, style = GlowType.secondary, color = c.textSecondary) }
                GlowSlider(
                    value = value,
                    onValueChange = { item.onSliderChanged?.invoke(it) },
                    valueRange = range,
                    steps = item.sliderSteps,
                    enabled = enabled,
                    onValueChangeFinished = { settingsRevision++ },
                )
                item.sliderPreview?.invoke(value)
            }
        }
        SettingsControl.TEXT -> SettingRow(
            item.title,
            modifier = rowModifier,
            subtitle = description,
            value = item.textValue?.takeIf { it.isNotBlank() }?.let { if (item.secret) "••••••" else it } ?: item.textPlaceholder,
            chevron = true,
            onClick = if (enabled) ({ editing = true }) else null,
        )
        SettingsControl.NAVIGATION -> SettingRow(
            item.title,
            modifier = rowModifier,
            subtitle = description,
            value = item.valueLabel,
            chevron = true,
            onClick = if (enabled) ({ item.destination?.let(onNavigate) ?: item.onClick?.invoke() }) else null,
        )
        SettingsControl.ACTION -> SettingRow(
            item.title,
            modifier = rowModifier,
            subtitle = description,
            value = item.valueLabel,
            onClick = if (enabled) ({ if (item.confirmationMessage != null) confirming = true else item.onClick?.invoke() }) else null,
        )
        SettingsControl.CUSTOM -> Box(rowModifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            item.customContent?.invoke { settingsRevision++ }
        }
    }

    if (choosing) {
        GlowSheet({ choosing = false }) {
            Text(item.title, style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(item.choices, key = { it.id }) { choice ->
                    SettingRow(
                        choice.label,
                        onClick = {
                            item.onChoiceSelected?.invoke(choice.id)
                            settingsRevision++
                            choosing = false
                        },
                        trailing = { GlowRadio(choice.id == item.selectedChoiceId) },
                    )
                }
            }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(item.textValue.orEmpty()) }
        GlowSheet({ editing = false }) {
            Text(item.title, style = GlowType.title, color = c.text, modifier = Modifier.padding(bottom = 8.dp))
            description?.let { Text(it, style = GlowType.secondary, color = c.textSecondary, modifier = Modifier.padding(bottom = 10.dp)) }
            GlowTextField(
                text,
                { text = it },
                placeholder = item.textPlaceholder.orEmpty(),
                singleLine = !item.multiline,
                minHeight = if (item.multiline) 120.dp else 50.dp,
                password = item.secret,
            )
            Spacer(Modifier.height(14.dp))
            PillButton("Save", Modifier.fillMaxWidth(), height = 48.dp) {
                item.onTextChanged?.invoke(text)
                settingsRevision++
                editing = false
            }
        }
    }
    if (confirming) {
        GlowSheet({ confirming = false }) {
            Text(item.title, style = GlowType.title, color = c.text)
            Text(item.confirmationMessage.orEmpty(), style = GlowType.bodyRegular, color = c.textSecondary, modifier = Modifier.padding(vertical = 10.dp))
            Row {
                PillButton("Cancel", Modifier.weight(1f), primary = false, height = 48.dp) { confirming = false }
                Spacer(Modifier.padding(5.dp))
                PillButton("Continue", Modifier.weight(1f), danger = true, height = 48.dp) {
                    confirming = false
                    item.onClick?.invoke()
                    settingsRevision++
                }
            }
        }
    }
}

/** A Metrolist page drawn by Metrolist, inside Sonder's navigation. */
@Composable
private fun HostedMetroPage(pageId: SettingsPageId) {
    val g = LocalGlow.current
    val back: () -> Unit = { g.pop() }
    Box(Modifier.fillMaxSize()) {
        when (pageId) {
            SettingsPageId.STORAGE -> StorageSettingsScreen(back) { g.push(Route.Downloads) }
            SettingsPageId.BACKUP_RESTORE -> BackupRestoreScreen(onNavigateBack = back)
            SettingsPageId.ABOUT -> AndroidAboutScreen(back)
            SettingsPageId.ANDROID_AUTO -> AndroidAutoScreen(onNavigateBack = back)
            SettingsPageId.EQUALIZER -> GlowScreen(showGlow = false) {
                Column(Modifier.fillMaxSize()) {
                    TopBar(onBack = back, title = "Equalizer")
                    Box(Modifier.weight(1f)) {
                        MetroEqScreen(rememberProfilePicker = { onPicked -> rememberMetroEqProfilePicker(onPicked) })
                    }
                }
            }
            else -> MetrolistSettingsScreen(
                onNavigateBack = back,
                onNavigateToDownloads = { g.push(Route.Downloads) },
                initialPage = pageId,
            )
        }
    }
}

// The routes GlowApp already knows, each now a Metrolist page.

@Composable
fun PlaybackSettingsScreen() = MetroSettingsScreen(SettingsPageId.PLAYER)

@Composable
fun StreamingQualityScreen() = MetroSettingsScreen(SettingsPageId.PLAYER)

@Composable
fun EqualizerScreen() = MetroSettingsScreen(SettingsPageId.EQUALIZER)

@Composable
fun PrivacyScreen() = MetroSettingsScreen(SettingsPageId.PRIVACY)

@Composable
fun StorageScreen() = MetroSettingsScreen(SettingsPageId.STORAGE)

@Composable
fun BackupScreen() = MetroSettingsScreen(SettingsPageId.BACKUP_RESTORE)

/** Last.fm, ListenBrainz and Discord, from Metrolist's integrations screen. */
@Composable
fun LastFmScreen() {
    val g = LocalGlow.current
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        IntegrationsScreen(
            onNavigateBack = { g.pop() },
            onNavigateToListenTogether = { g.push(Route.ListenTogether) },
        )
    }
}

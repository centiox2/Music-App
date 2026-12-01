package com.sonder.ui.glow

import kotlinx.coroutines.delay
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.metrolist.android.LocalListenTogetherManager
import com.metrolist.android.listentogether.AndroidListenTogetherManager
import com.metrolist.android.locale.AppLocale
import com.metrolist.android.playback.LocalPlayerConnection
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.shared.auth.AuthManager
import com.metrolist.shared.ui.listentogether.ListenTogetherGlobalEvents
import com.metrolist.shared.listentogether.parseListenTogetherInvitation
import com.metrolist.shared.playback.LocalPlayerSession
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.applyContentRegion
import com.sonder.backend.links.MusicLink
import com.sonder.backend.links.PlayerDeepLink
import org.koin.compose.koinInject

/**
 * What Metrolist's own app root sets up before any screen shows — the signed-in
 * session, the content region, the player connection and a resumed Listen
 * Together room — and then the Cover Glow interface on top.
 */
@Composable
fun SonderRoot(incomingIntent: Intent?, onIncomingIntentConsumed: (Intent) -> Unit) {
    val context = LocalContext.current
    val connection = koinInject<PlayerConnection>()
    val authManager = remember { AuthManager() }
    LaunchedEffect(authManager) {
        authManager.restorePersistedSession()
        authManager.restoreSession()
    }
    LaunchedEffect(connection) { connection.ensureConnected() }

    // Applied when they change rather than on every recomposition of the app root.
    val darkTheme = isSystemInDarkTheme()
    LaunchedEffect(darkTheme) { Settings.shared.systemInDarkTheme = darkTheme }
    val contentCountry = Settings.shared.contentCountry
    val contentLanguage = Settings.shared.contentLanguage
    val systemLocale = AppLocale.systemLocale(context)
    LaunchedEffect(contentCountry, contentLanguage, systemLocale) {
        GlobalYouTube.applyContentRegion(
            contentCountry = contentCountry,
            contentLanguage = contentLanguage,
            systemLocale = systemLocale,
        )
    }

    var listenTogether by remember(connection) { mutableStateOf(AndroidListenTogetherManager.currentManager) }
    LaunchedEffect(connection) {
        if (listenTogether == null && Settings.shared.listenTogetherDesktopSession.isNotBlank()) {
            listenTogether = AndroidListenTogetherManager.initialize(context, connection)
        }
    }
    LaunchedEffect(Unit) {
        // Screens start the manager on demand; pick it up once one has.
        while (listenTogether == null) {
            delay(1_000)
            listenTogether = AndroidListenTogetherManager.currentManager
        }
    }

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        val invite = sequenceOf(intent.dataString, intent.getStringExtra(Intent.EXTRA_TEXT))
            .filterNotNull()
            .firstNotNullOfOrNull { text -> text.split(Regex("\\s+")).firstNotNullOfOrNull(::parseListenTogetherInvitation) }
        when {
            invite != null -> ListenTogetherInvites.pending.value = invite
            PlayerDeepLink.consume(intent) -> Unit
            else -> MusicLink.consume(intent)
        }
        onIncomingIntentConsumed(intent)
    }

    CompositionLocalProvider(
        LocalPlayerConnection provides connection,
        LocalPlayerSession provides connection,
        LocalListenTogetherManager provides listenTogether,
    ) {
        GlowTheme {
            listenTogether?.let { manager -> ListenTogetherGlobalEvents(manager) { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() } }
            GlowApp()
        }
    }
}

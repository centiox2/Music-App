package com.sonder.ui.glow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Close
import com.metrolist.android.listentogether.AndroidListenTogetherManager
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.shared.cast.CastConnectionStatus
import com.metrolist.shared.cast.CastProtocol
import com.metrolist.shared.listentogether.ListenTogetherConnectionState
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.listentogether.ListenTogetherRoomRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.koinInject
import kotlin.math.roundToInt

private val MEMBER_COLORS = listOf(0xFF9CC9BA, 0xFFF2A341, 0xFFF08CAE, 0xFF8FB3E0, 0xFFC7A6F2)

/** Metrolist's room codes: eight letters and digits, shown as two groups of four. */
private const val ROOM_CODE_LENGTH = 8

/** A room code from an opened invite link, waiting for the join page. */
object ListenTogetherInvites {
    val pending = MutableStateFlow<String?>(null)
}

/** Metrolist's Listen Together manager, started on first use as Metrolist does. */
@Composable
internal fun rememberListenTogether(): ListenTogetherManager {
    val context = LocalContext.current
    val connection = koinInject<PlayerConnection>()
    return remember(connection) { AndroidListenTogetherManager.initialize(context, connection) }
}

@Composable
fun DevicesScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    val context = LocalContext.current
    val connection = koinInject<PlayerConnection>()
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val cast by connection.castState.collectAsStateWithLifecycle()
    val castDevices by connection.castDevices.collectAsStateWithLifecycle()
    var output by remember { mutableStateOf(localOutput(audio)) }
    DisposableEffect(connection) {
        connection.startCastDiscovery()
        onDispose { connection.stopCastDiscovery() }
    }
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) }
    // Follows the hardware volume keys and headphones coming and going while the sheet is open.
    LaunchedEffect(Unit) {
        while (true) {
            delay(400)
            output = localOutput(audio)
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            if (kotlin.math.abs(now - volume) > 0.5f / max) volume = now
        }
    }
    val casting = cast.isConnected || cast.status == CastConnectionStatus.CONNECTING

    Box(Modifier.fillMaxSize().background(c.base)) {
        CoverGlow(g.player.song?.thumbnailUrl, height = 800.dp, intensity = 0.45f)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            TopBar(onBack = { g.devicesOpen = false }, title = "Devices & listening", centered = true, backIcon = Icons.Rounded.KeyboardArrowDown)
            GroupLabel("Playing on")
            GlassCard(Modifier.padding(horizontal = 20.dp)) {
                DeviceRow(
                    name = output.first,
                    detail = output.second,
                    icon = if (output.third) Icons.Rounded.Headphones else Icons.Rounded.PhoneAndroid,
                    active = !casting,
                ) { if (casting) connection.disconnectCast() }
                castDevices.forEach { device ->
                    CardDivider()
                    val current = cast.device?.id == device.id
                    DeviceRow(
                        name = device.name,
                        detail = when {
                            current && cast.status == CastConnectionStatus.CONNECTED -> "Casting"
                            current && cast.status == CastConnectionStatus.CONNECTING -> "Connecting…"
                            else -> device.protocol.label()
                        },
                        icon = Icons.Rounded.Cast,
                        active = current && cast.isConnected,
                    ) { if (current) connection.disconnectCast() else connection.castTo(device) }
                }
            }
            if (castDevices.isEmpty()) {
                Text(
                    "Looking for Chromecast, DLNA and Sonos speakers on this Wi-Fi…",
                    style = GlowType.secondary,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
                )
            }
            GroupLabel("Volume")
            VolumeBar(
                value = if (cast.isConnected) cast.volume else volume,
                label = if (cast.isConnected) cast.device?.name ?: "Cast device" else output.first,
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                if (cast.isConnected) {
                    connection.setVolume(it)
                } else {
                    volume = it
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0)
                }
            }
            Spacer(Modifier.height(8.dp))
            GroupLabel("Listen together")
            ListenTogetherLink()
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** Where this phone's own audio goes: name, kind, and whether it's headphones. */
private fun localOutput(audio: AudioManager): Triple<String, String, Boolean> {
    val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    val preferred = listOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "Bluetooth",
        AudioDeviceInfo.TYPE_USB_HEADSET to "USB audio",
        AudioDeviceInfo.TYPE_USB_DEVICE to "USB audio",
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "Wired",
        AudioDeviceInfo.TYPE_WIRED_HEADSET to "Wired",
    )
    for ((type, kind) in preferred) {
        val device = outputs.firstOrNull { it.type == type } ?: continue
        val name = device.productName?.toString()?.takeIf { it.isNotBlank() && kind == "Bluetooth" } ?: "Headphones"
        return Triple(name, kind, true)
    }
    return Triple("This phone", "Speaker", false)
}

private fun CastProtocol.label(): String = when (this) {
    CastProtocol.GOOGLE_CAST -> "Chromecast"
    CastProtocol.DLNA -> "DLNA"
    CastProtocol.SONOS -> "Sonos"
    CastProtocol.FCAST -> "FCast"
}

@Composable
private fun DeviceRow(
    name: String,
    detail: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = Glow.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (active) c.primary else c.glassStrong),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (active) c.onPrimary else c.text, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            GlowText(name, GlowType.body.copy(fontSize = 16.sp), maxLines = 1)
            GlowText(detail, GlowType.secondary, color = c.textSecondary)
        }
        if (active) Icon(Icons.Rounded.Check, "Playing here", tint = c.text, modifier = Modifier.size(22.dp))
    }
}

/** In the devices sheet: where a session stands, and a way to its page. */
@Composable
private fun ListenTogetherLink() {
    val g = LocalGlow.current
    val inRoom by (AndroidListenTogetherManager.currentManager?.isInRoom ?: MutableStateFlow(false)).collectAsStateWithLifecycle()
    val room by (AndroidListenTogetherManager.currentManager?.roomState ?: MutableStateFlow(null)).collectAsStateWithLifecycle()
    GlassCard(Modifier.padding(horizontal = 20.dp)) {
        SettingRow(
            if (inRoom) "Session is live" else "Listen together",
            icon = Icons.Rounded.Groups,
            subtitle = if (inRoom) "${room?.users?.size ?: 1} listening" else "Hear the same song as friends, in sync",
            chevron = true,
        ) {
            g.devicesOpen = false
            g.playerOpen = false
            g.push(Route.ListenTogether)
        }
    }
}

/** Listen together, a page of its own: start or join a session, and run it. */
@Composable
fun ListenTogetherScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    Box(Modifier.fillMaxSize().background(c.base)) {
        CoverGlow(g.player.song?.thumbnailUrl, height = 620.dp, intensity = 0.5f)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
        ) {
            TopBar(onBack = { g.pop() }, title = "Listen together", centered = true, actions = {
                IconTap(Icons.Rounded.Settings, "Listen together settings") { g.push(Route.ListenTogetherSettings) }
            })
            Text(
                "Play music with friends, wherever they are. Everyone hears the same song at the same moment, and the host picks what plays.",
                style = GlowType.bodyRegular.copy(fontSize = 16.sp),
                color = c.textSecondary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            )
            ListenTogetherCard()
            Spacer(Modifier.height(140.dp))
        }
    }
}

@Composable
private fun ListenTogetherCard() {
    val g = LocalGlow.current
    val c = Glow.colors
    val manager = rememberListenTogether()
    val room by manager.roomState.collectAsStateWithLifecycle()
    val role by manager.role.collectAsStateWithLifecycle()
    val me by manager.userId.collectAsStateWithLifecycle()
    val name by manager.username.collectAsStateWithLifecycle()
    val connection by manager.connectionState.collectAsStateWithLifecycle()
    val requesting by manager.roomRequestPending.collectAsStateWithLifecycle()
    val joinRequests by manager.pendingJoinRequests.collectAsStateWithLifecycle()
    val suggestions by manager.pendingSuggestions.collectAsStateWithLifecycle()
    var draftName by remember(name) { mutableStateOf(name) }

    GlassCard(Modifier.padding(horizontal = 20.dp)) {
        Column(Modifier.padding(16.dp)) {
            val state = room
            if (state == null) {
                Text("Start a session", style = GlowType.title, color = c.text)
                Text(
                    "Everyone hears the same song, in sync. Friends join with a code.",
                    style = GlowType.bodyRegular,
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )
                if (connection == ListenTogetherConnectionState.ERROR) {
                    Text("Couldn't reach the Listen Together server", style = GlowType.secondary, color = c.danger, modifier = Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(14.dp))
                GlowTextField(draftName, { draftName = it }, label = "Your name", placeholder = "Shown to everyone in the session")
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton(
                        if (requesting) "Starting…" else "Start session",
                        Modifier.weight(1f),
                        height = 48.dp,
                        enabled = !requesting && draftName.isNotBlank(),
                    ) {
                        manager.setUsername(draftName.trim())
                        if (!manager.createRoom(draftName.trim())) g.notify("Couldn't start a session")
                    }
                    PillButton("Join", Modifier.weight(1f), primary = false, height = 48.dp) {
                        if (draftName.isNotBlank()) manager.setUsername(draftName.trim())
                        g.push(Route.JoinSession)
                    }
                }
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Session is live", style = GlowType.title, color = c.text)
                    Text(
                        if (role == ListenTogetherRoomRole.HOST) "You pick what plays" else "The host picks what plays",
                        style = GlowType.bodyRegular,
                        color = c.textSecondary,
                    )
                }
                val dot = if (connection == ListenTogetherConnectionState.CONNECTED) Color(0xFF5FD9A6) else Color(0xFFF2A341)
                Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (c.isDark) Color.Black.copy(alpha = 0.25f) else c.glassStrong).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Join code", style = GlowType.secondary, color = c.textSecondary)
                    Text(
                        state.roomCode.chunked(4).joinToString(" - ").uppercase(),
                        style = GlowType.title.copy(fontSize = 24.sp, letterSpacing = 4.sp),
                        color = c.text,
                    )
                }
                Text(
                    "Copy link",
                    style = GlowType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = c.text,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.glassStrong).clickable {
                        (g.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                            .setPrimaryClip(ClipData.newPlainText("Invite", manager.roomLink() ?: state.roomCode))
                        g.notify("Invite link copied")
                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            state.users.forEachIndexed { i, user ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    InitialAvatar(
                        user.username.ifBlank { "?" },
                        size = 40.dp,
                        background = Color(MEMBER_COLORS[i % MEMBER_COLORS.size]),
                        textColor = Color(0xFF111111),
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        if (user.userId == me) "You" else user.username,
                        style = GlowType.body.copy(fontSize = 16.sp),
                        color = c.text,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        when {
                            user.isHost -> "Host"
                            !user.isConnected -> "Away"
                            else -> "Listening"
                        },
                        style = GlowType.secondary,
                        color = c.textSecondary,
                    )
                    if (role == ListenTogetherRoomRole.HOST && user.userId != me) {
                        IconTap(Icons.Rounded.Close, "Remove ${user.username}", size = 34.dp, iconSize = 18.dp) { manager.kickUser(user.userId) }
                    }
                }
            }
            if (role == ListenTogetherRoomRole.HOST && joinRequests.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Asking to join", style = GlowType.secondary, color = c.textSecondary)
                joinRequests.forEach { request ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(request.username, style = GlowType.body, color = c.text, modifier = Modifier.weight(1f))
                        PillButton("Let in", height = 36.dp) { manager.approveJoin(request.userId) }
                        Spacer(Modifier.width(8.dp))
                        PillButton("Decline", primary = false, height = 36.dp) { manager.rejectJoin(request.userId) }
                    }
                }
            }
            if (role == ListenTogetherRoomRole.HOST && suggestions.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Suggested songs", style = GlowType.secondary, color = c.textSecondary)
                suggestions.forEach { suggestion ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(suggestion.trackInfo.title, style = GlowType.body, color = c.text, maxLines = 1)
                            Text("${suggestion.trackInfo.artist} · from ${suggestion.fromUsername}", style = GlowType.secondary, color = c.textSecondary, maxLines = 1)
                        }
                        IconTap(Icons.Rounded.Check, "Add to queue", size = 34.dp, iconSize = 18.dp) { manager.approveSuggestion(suggestion.id) }
                        IconTap(Icons.Rounded.Close, "Decline", size = 34.dp, iconSize = 18.dp) { manager.rejectSuggestion(suggestion.id) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Invite friends", Modifier.weight(1f), height = 48.dp) {
                    g.shareUrl("Listen with me", manager.roomLink() ?: state.roomCode)
                }
                PillButton(if (role == ListenTogetherRoomRole.HOST) "End session" else "Leave", Modifier.weight(1f), primary = false, height = 48.dp) {
                    manager.leaveRoom()
                }
            }
        }
    }
}

// ---- Join a session ----

@Composable
fun JoinSessionScreen() {
    val g = LocalGlow.current
    val c = Glow.colors
    val manager = rememberListenTogether()
    val invite by ListenTogetherInvites.pending.collectAsStateWithLifecycle()
    val name by manager.username.collectAsStateWithLifecycle()
    val inRoom by manager.isInRoom.collectAsStateWithLifecycle()
    val waiting by manager.joinRequestPending.collectAsStateWithLifecycle()
    val requesting by manager.roomRequestPending.collectAsStateWithLifecycle()
    var field by remember { mutableStateOf(TextFieldValue("")) }
    var draftName by remember(name) { mutableStateOf(name) }
    LaunchedEffect(invite) {
        invite?.let {
            val code = it.filter(Char::isLetterOrDigit).uppercase().take(ROOM_CODE_LENGTH)
            field = TextFieldValue(code, TextRange(code.length))
            ListenTogetherInvites.pending.value = null
        }
    }
    LaunchedEffect(inRoom) {
        if (inRoom) {
            g.pop()
            g.playerOpen = true
        }
    }
    val code = field.text

    Box(Modifier.fillMaxSize().background(c.base)) {
        CoverGlow(null, height = 520.dp, intensity = 0.5f)
        Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            TopBar(onBack = { if (waiting) manager.cancelJoinRequest(); g.pop() }, title = "Listen together", centered = true)
            Column(Modifier.padding(horizontal = 20.dp).weight(1f).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(16.dp))
                Text("Join a session", style = GlowType.display.copy(fontSize = 30.sp), color = c.text)
                Text(
                    "Enter the code your friend shared. You'll hear the same song at the same moment.",
                    style = GlowType.bodyRegular.copy(fontSize = 16.sp),
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(24.dp))
                Text("Session code", style = GlowType.secondary, color = c.textSecondary)
                Spacer(Modifier.height(8.dp))
                BasicTextField(
                    value = field,
                    onValueChange = { v ->
                        val clean = v.text.filter(Char::isLetterOrDigit).uppercase().take(ROOM_CODE_LENGTH)
                        field = TextFieldValue(clean, TextRange(clean.length))
                    },
                    singleLine = true,
                    cursorBrush = SolidColor(Color.Transparent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    decorationBox = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            (0 until ROOM_CODE_LENGTH).forEach { i ->
                                if (i == ROOM_CODE_LENGTH / 2) {
                                    Text("-", style = GlowType.title, color = c.textTertiary, modifier = Modifier.padding(horizontal = 4.dp))
                                }
                                val focused = i == code.length.coerceAtMost(ROOM_CODE_LENGTH - 1)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .padding(horizontal = 2.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.glass)
                                        .border(1.5.dp, if (focused) c.text else c.divider, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(code.getOrNull(i)?.toString() ?: "", style = GlowType.title.copy(fontSize = 20.sp), color = c.text)
                                }
                            }
                        }
                    },
                )
                Spacer(Modifier.height(20.dp))
                GlowTextField(draftName, { draftName = it }, label = "Your name", placeholder = "Shown to everyone in the session")
                if (waiting) {
                    Spacer(Modifier.height(14.dp))
                    Text("Waiting for the host to let you in…", style = GlowType.secondary, color = c.textSecondary)
                }
            }
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PillButton(
                    if (requesting || waiting) "Joining…" else "Join session",
                    Modifier.fillMaxWidth(),
                    enabled = code.length == ROOM_CODE_LENGTH && draftName.isNotBlank() && !requesting && !waiting,
                ) {
                    manager.setUsername(draftName.trim())
                    if (!manager.joinRoom(code, draftName.trim())) g.notify("Couldn't join")
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "The host controls playback. You can leave any time.",
                    style = GlowType.secondary,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// ---- Listen together settings ----

@Composable
fun ListenTogetherSettingsPage() {
    val c = Glow.colors
    val manager = rememberListenTogether()
    val name by manager.username.collectAsStateWithLifecycle()
    val server by manager.serverUrl.collectAsStateWithLifecycle()
    val autoJoin by manager.autoApproveJoinRequests.collectAsStateWithLifecycle()
    val autoSuggest by manager.autoApproveSongSuggestions.collectAsStateWithLifecycle()
    val syncVolume by manager.syncHostVolume.collectAsStateWithLifecycle()
    val blocked by manager.blockedUsernames.collectAsStateWithLifecycle()
    var draftName by remember(name) { mutableStateOf(name) }
    var draftServer by remember(server) { mutableStateOf(server) }
    SettingsPage("Listen together") {
        GroupLabel("You")
        Column(Modifier.padding(horizontal = 20.dp)) {
            GlowTextField(draftName, { draftName = it; if (it.isNotBlank()) manager.setUsername(it.trim()) }, label = "Your name")
        }
        GroupLabel("When you host")
        GlassCard(Modifier.padding(horizontal = 20.dp)) {
            SwitchRow("Let people in automatically", autoJoin, manager::setAutoApproveJoinRequests, subtitle = "Otherwise you approve each one")
            CardDivider()
            SwitchRow("Add suggestions automatically", autoSuggest, manager::setAutoApproveSongSuggestions, subtitle = "Songs friends suggest go straight into the queue")
            CardDivider()
            SwitchRow("Sync your volume", syncVolume, manager::setSyncHostVolume, subtitle = "Guests follow the host's volume")
        }
        GroupLabel("Server")
        Column(Modifier.padding(horizontal = 20.dp)) {
            GlowTextField(draftServer, { draftServer = it }, label = "Server address", placeholder = "wss://…")
            Spacer(Modifier.height(10.dp))
            PillButton("Use this server", Modifier.fillMaxWidth(), primary = false, height = 44.dp, enabled = draftServer.isNotBlank() && draftServer != server) {
                manager.setServerUrl(draftServer.trim())
            }
        }
        if (blocked.isNotEmpty()) {
            GroupLabel("Blocked")
            Text(
                blocked.sorted().joinToString(", "),
                style = GlowType.bodyRegular,
                color = c.textSecondary,
                modifier = Modifier.padding(horizontal = 22.dp),
            )
        }
    }
}

/**
 * The volume control: one wide glass bar that fills as it rises, dragged or
 * tapped anywhere along it. Icon and percentage sit inside it.
 */
@Composable
private fun VolumeBar(value: Float, label: String, modifier: Modifier = Modifier, onChange: (Float) -> Unit) {
    val c = Glow.colors
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: value).coerceIn(0f, 1f)
    val fill by androidx.compose.animation.core.animateFloatAsState(shown, if (dragging != null) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(stiffness = 600f), label = "volumeFill")
    val height by androidx.compose.animation.core.animateDpAsState(if (dragging != null) 62.dp else 56.dp, label = "volumeHeight")
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(18.dp))
                .background(c.glass)
                .dpadAdjust(
                    onDecrease = { onChange((value - 0.05f).coerceIn(0f, 1f)) },
                    onIncrease = { onChange((value + 0.05f).coerceIn(0f, 1f)) },
                )
                .pointerInput(Unit) {
                    detectTapGestures { offset -> onChange((offset.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { dragging?.let(onChange); dragging = null },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        val v = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragging = v
                        onChange(v)
                    }
                }
                .semantics {
                    contentDescription = "Volume"
                    stateDescription = "${(shown * 100).roundToInt()}%"
                },
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(c.text.copy(alpha = 0.92f)))
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val icon = when {
                    shown <= 0.001f -> Icons.AutoMirrored.Rounded.VolumeOff
                    shown < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                }
                // Dark over the white fill, light over the glass.
                Icon(icon, null, tint = if (fill > 0.08f) c.base else c.text, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                Text(
                    "${(shown * 100).roundToInt()}%",
                    style = GlowType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = if (fill > 0.9f) c.base else c.text,
                )
            }
        }
        Text(label, style = GlowType.secondary, color = c.textSecondary, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

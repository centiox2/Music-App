package com.sonder.ui.glow

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shown when Sonder crashed: what happened, and a way back in. Replaces Metrolist's crash screen. */
@Composable
fun SonderCrashScreen(
    crashLog: String,
    onRestart: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    GlowTheme {
        val c = Glow.colors
        Box(Modifier.fillMaxSize().background(c.base)) {
            CoverGlow(null, height = 520.dp, intensity = 0.4f)
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
                Spacer(Modifier.height(24.dp))
                Text("Sonder stopped", style = GlowType.display.copy(fontSize = 32.sp), color = c.text)
                Text(
                    "Something went wrong and the app had to close. Sharing the log below helps fix it.",
                    style = GlowType.bodyRegular.copy(fontSize = 16.sp),
                    color = c.textSecondary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.glass)
                        .padding(12.dp),
                ) {
                    Text(
                        crashLog,
                        style = GlowType.caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                        color = c.textSecondary,
                        modifier = Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),
                    )
                }
                Spacer(Modifier.height(16.dp))
                PillButton("Open Sonder again", Modifier.fillMaxWidth(), height = 50.dp, onClick = onRestart)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Share log", Modifier.weight(1f), primary = false, height = 46.dp, onClick = onShare)
                    PillButton("Close", Modifier.weight(1f), primary = false, height = 46.dp, onClick = onClose)
                }
            }
        }
    }
}

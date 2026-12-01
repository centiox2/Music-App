package com.music.bitchord.ui.glow.lyrics

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.music.bitchord.ui.glow.Glow

/**
 * The Material colours Metrolist's lyrics view, menu and dialogs draw with, taken from Sonder's
 * own palette (and [surface], the cover-tinted sheet colour where there is one), so they look
 * at home in the glass UI while keeping Metrolist's layouts.
 */
@Composable
fun MetrolistTheme(surface: Color? = null, content: @Composable () -> Unit) {
    val c = Glow.colors
    val sheet = surface ?: c.sheet
    val scheme = remember(c, sheet) {
        val raised = c.glass.compositeOver(sheet)
        val raisedMore = c.glassStrong.compositeOver(sheet)
        if (c.isDark) {
            darkColorScheme(
                primary = c.primary,
                onPrimary = c.onPrimary,
                primaryContainer = raisedMore,
                onPrimaryContainer = c.text,
                secondary = c.textSecondary,
                onSecondary = c.base,
                secondaryContainer = raisedMore,
                onSecondaryContainer = c.text,
                tertiary = c.accent,
                background = c.base,
                onBackground = c.text,
                surface = sheet,
                onSurface = c.text,
                surfaceVariant = raised,
                onSurfaceVariant = c.textSecondary,
                surfaceContainerLowest = sheet,
                surfaceContainerLow = sheet,
                surfaceContainer = raised,
                surfaceContainerHigh = raised,
                surfaceContainerHighest = raisedMore,
                outline = c.textTertiary,
                outlineVariant = c.divider,
                error = c.danger,
            )
        } else {
            lightColorScheme(
                primary = c.primary,
                onPrimary = c.onPrimary,
                primaryContainer = raisedMore,
                onPrimaryContainer = c.text,
                secondary = c.textSecondary,
                onSecondary = Color.White,
                secondaryContainer = raisedMore,
                onSecondaryContainer = c.text,
                tertiary = c.accent,
                background = c.base,
                onBackground = c.text,
                surface = sheet,
                onSurface = c.text,
                surfaceVariant = raised,
                onSurfaceVariant = c.textSecondary,
                surfaceContainerLowest = sheet,
                surfaceContainerLow = sheet,
                surfaceContainer = raised,
                surfaceContainerHigh = raised,
                surfaceContainerHighest = raisedMore,
                outline = c.textTertiary,
                outlineVariant = c.divider,
                error = c.danger,
            )
        }
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, content = content)
}

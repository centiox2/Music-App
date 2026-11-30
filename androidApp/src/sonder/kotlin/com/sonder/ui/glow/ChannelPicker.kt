package com.sonder.ui.glow

import androidx.compose.runtime.Composable

/**
 * Choosing which channel of the Google account to use. Metrolist's sign-in
 * screen lists the account's channels and stores the choice, so this opens it
 * in channel mode. Opened from Settings → account → Switch channel.
 */
@Composable
fun ChannelPickerSheet(afterSignIn: Boolean, onDismiss: () -> Unit) {
    if (afterSignIn) {
        // Metrolist's sign-in already asked which channel when the account has several.
        onDismiss()
        return
    }
    SignInFlow(onFinished = onDismiss, closable = true, switchChannel = true)
}

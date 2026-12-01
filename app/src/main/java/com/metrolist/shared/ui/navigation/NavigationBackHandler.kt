package com.metrolist.shared.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/** Metrolist's back handler, on the activity's back dispatcher. Returns no predictive-back progress. */
@Composable
fun NavigationBackHandler(
    enabled: Boolean = true,
    onBackCancelled: () -> Unit = {},
    onBack: () -> Unit,
): Float {
    BackHandler(enabled = enabled, onBack = onBack)
    return 0f
}

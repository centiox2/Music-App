package com.metrolist.shared.ui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ToggleButtonShapes

/** Metrolist pins the morphing corners; Sonder's buttons keep the shapes as given. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun ToggleButtonShapes.withStaticCorners(): ToggleButtonShapes = this

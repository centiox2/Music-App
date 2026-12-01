package com.metrolist.shared.ui.tv

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** TV focus rings: Sonder draws its own, so the ported lyrics code leaves the element as it is. */
@Suppress("UNUSED_PARAMETER")
fun Modifier.tvFocusHighlight(
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = Color.Unspecified,
    borderWidth: Dp = 2.dp,
): Modifier = this

package com.metrolist.shared.ui.utils

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import coil3.Image
import coil3.toBitmap

/** Coil's image as a Compose bitmap (Metrolist's Android actual). */
fun Image.toImageBitmap(): ImageBitmap = toBitmap().asImageBitmap()

/** Android bitmaps need no marking (Metrolist's Android actual). */
internal fun ImageBitmap.markPixelsImmutable() = Unit

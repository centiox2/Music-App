package com.metrolist.shared.generated.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

/** Stands in for Compose Multiplatform's resource lookup: the ported Metrolist code reads English text. */
class StringResource(val key: String, val value: String)

private fun StringResource.format(args: Array<out Any>): String {
    if (args.isEmpty()) return value
    return runCatching { String.format(java.util.Locale.getDefault(), value, *args) }.getOrDefault(value)
}

@Composable
fun stringResource(resource: StringResource): String = resource.value

@Composable
fun stringResource(resource: StringResource, vararg formatArgs: Any): String = resource.format(formatArgs)

suspend fun getString(resource: StringResource): String = resource.value

suspend fun getString(resource: StringResource, vararg formatArgs: Any): String = resource.format(formatArgs)

class PluralsResource(val key: String, val one: String, val other: String)

@Composable
fun pluralStringResource(resource: PluralsResource, quantity: Int, vararg formatArgs: Any): String {
    val pattern = if (quantity == 1) resource.one else resource.other
    return runCatching { String.format(java.util.Locale.getDefault(), pattern, *formatArgs) }.getOrDefault(pattern)
}

/** An Android drawable/mipmap standing in for a Compose Multiplatform drawable resource. */
class DrawableResource(val id: Int)

@Composable
fun painterResource(resource: DrawableResource): androidx.compose.ui.graphics.painter.Painter {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap = androidx.compose.runtime.remember(resource.id) {
        val d = androidx.core.content.ContextCompat.getDrawable(context, resource.id)!!
        d.toBitmap(192, 192).asImageBitmap()
    }
    return androidx.compose.ui.graphics.painter.BitmapPainter(bitmap)
}

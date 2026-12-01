package com.metrolist.shared.generated.resources

import androidx.compose.runtime.Composable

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

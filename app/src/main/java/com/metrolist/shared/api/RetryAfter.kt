package com.metrolist.shared.api

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** A Retry-After header (seconds, or an HTTP date) as milliseconds from now. */
internal fun parseRetryAfter(value: String?): Long? {
    val text = value?.trim().orEmpty()
    text.toLongOrNull()?.let { return it.coerceAtLeast(0L) * 1000L }
    val target = runCatching { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        .getOrNull() ?: return null
    return (target - System.currentTimeMillis()).coerceAtLeast(0L)
}

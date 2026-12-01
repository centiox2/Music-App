package com.metrolist.shared.state

import java.util.Locale

/** The language and region lyrics lookups ask for: the phone's own. */
object GlobalYouTube {
    const val SYSTEM = "system"

    data class ContentLocale(val hl: String, val gl: String)

    val contentLocale: ContentLocale
        get() {
            val locale = Locale.getDefault()
            return ContentLocale(locale.toLanguageTag().ifBlank { "en" }, locale.country.ifBlank { "US" })
        }
}

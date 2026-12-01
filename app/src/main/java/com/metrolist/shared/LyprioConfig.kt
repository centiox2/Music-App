package com.metrolist.shared

/**
 * Lyprio is Metrolist's own lyrics service; it answers only signed requests. Its address and
 * signing key come from the build (LYPRIO_BASE_URL and LYPRIO_HMAC_KEY, as gradle properties or
 * environment variables). Without them Lyprio is skipped and the other sources answer instead.
 */
object BuildConfig {
    val LYPRIO_BASE_URL: String get() = com.music.bitchord.BuildConfig.LYPRIO_BASE_URL
    val LYPRIO_HMAC_KEY: String get() = com.music.bitchord.BuildConfig.LYPRIO_HMAC_KEY
}

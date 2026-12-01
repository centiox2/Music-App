package com.metrolist.shared.model

enum class LyricsProvider {
    AUTO,
    USER,
    LYPRIO,
    BETTERLYRICS,
    LRCRED,
    UNISON,
    SIMPMUSIC,
    LRCLIB,
    KUGOU,
    PAXSENIX,
    YOUTUBESUBTITLE,
    YOUTUBE,
    ;

    companion object {
        val alwaysLastFallbacks: List<LyricsProvider> = listOf(YOUTUBESUBTITLE, YOUTUBE)

        val userConfigurable: List<LyricsProvider> =
            listOf(LYPRIO, BETTERLYRICS, LRCRED, UNISON, LRCLIB, KUGOU, PAXSENIX)

        private val legacyDefaultUserOrders =
            listOf(
                listOf("LYRICSPLUS", "BETTERLYRICS", "LRCLIB", "KUGOU"),
                listOf("BETTERLYRICS", "UNISON", "LRCLIB", "KUGOU", "PAXSENIX", "LYRICSPLUS", "ZEMER"),
                listOf("LYPRIO", "BETTERLYRICS", "UNISON", "LRCLIB", "KUGOU", "PAXSENIX", "LYRICSPLUS", "ZEMER"),
            )

        val afterUserLyricsFallbacks: List<LyricsProvider> = listOf(YOUTUBESUBTITLE, YOUTUBE)

        val lyprioFallbacks: List<LyricsProvider> = listOf(LRCRED, LRCLIB)

        fun automaticFetchOrder(providers: List<LyricsProvider>): List<LyricsProvider> =
            ((listOf(LYPRIO) + lyprioFallbacks).filter { it in providers } + providers).distinct()

        fun parseTokenFromSettings(token: String): LyricsProvider? {
            val t = token.trim()
            if (t.isEmpty()) return null
            entries.find { it.name == t }?.let { return it }
            return when (t) {
                "User" -> USER
                "Lyprio" -> LYPRIO
                "BetterLyrics" -> BETTERLYRICS
                "lrc.red" -> LRCRED
                "Unison" -> UNISON
                "LrcLib" -> LRCLIB
                "KuGou" -> KUGOU
                "Paxsenix" -> PAXSENIX
                "SimpMusic" -> SIMPMUSIC
                "YouTubeSubtitle", "YouTube Subtitle" -> YOUTUBESUBTITLE
                "YouTube Music", "YouTube" -> YOUTUBE
                else -> null
            }
        }

        fun parseUserOrderFromStoredCsv(csv: String): List<LyricsProvider> {
            val parsed =
                csv.split(",").mapNotNull { parseTokenFromSettings(it) }.filter { it != AUTO }
            if (parsed.isEmpty() || isLegacyDefaultUserOrder(csv, parsed)) {
                return userConfigurable
            }
            val withoutFallbacks = parsed.filter { it !in alwaysLastFallbacks }
            val seen = mutableSetOf<LyricsProvider>()
            for (p in withoutFallbacks) {
                if (p in userConfigurable) seen.add(p)
            }
            val ordered = seen.toMutableList()
            for (p in userConfigurable) {
                if (p !in ordered) ordered.add(p)
            }
            return ordered
        }

        fun parseEnabledFromStoredCsv(csv: String): Set<LyricsProvider> {
            val trimmed = csv.trim()
            if (trimmed.equals("NONE", ignoreCase = true)) return emptySet()
            if (trimmed.isBlank()) return userConfigurable.toSet()
            val parsed =
                trimmed.split(",").mapNotNull { parseTokenFromSettings(it) }.filter { it in userConfigurable }
            if (isLegacyDefaultUserOrder(csv, parsed)) {
                return userConfigurable.toSet()
            }
            return parsed.toSet()
        }

        private fun isLegacyDefaultUserOrder(
            csv: String,
            parsed: List<LyricsProvider>,
        ): Boolean =
            csv.split(",").mapNotNull {
                when (val token = it.trim()) {
                    "LyricsPlus", "LYRICSPLUS" -> "LYRICSPLUS"
                    "Zemer", "ZEMER" -> "ZEMER"
                    else -> parseTokenFromSettings(token)?.takeIf { provider -> provider in parsed }?.name
                }
            } in legacyDefaultUserOrders

        fun preferredProvidersForFetch(
            userOrder: List<LyricsProvider>,
            enabled: Set<LyricsProvider>,
            youtubeCaptionsEnabled: Boolean,
            preferVideoProviders: Boolean = false,
        ): List<LyricsProvider> {
            val userEnabled = userOrder.filter { it in enabled }
            val fallbacks = afterUserLyricsFallbacks.filter { it != YOUTUBESUBTITLE || youtubeCaptionsEnabled }
            if (userEnabled.isEmpty()) {
                return fallbacks
            }
            if (!preferVideoProviders) {
                return userEnabled + fallbacks
            }
            return (fallbacks + userEnabled).distinct()
        }
    }
}

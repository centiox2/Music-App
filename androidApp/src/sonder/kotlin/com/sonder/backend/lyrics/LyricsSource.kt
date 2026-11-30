package com.sonder.backend.lyrics

import com.metrolist.shared.model.LyricsProvider

/**
 * The lyrics sources the Cover Glow menus list, one per Metrolist
 * [LyricsProvider]. Order, enabling and fetching all belong to Metrolist
 * (`Settings.shared.lyricsProviderOrder` / `lyricsEnabledProviders`); this only
 * gives each provider the label and blurb the menus show.
 */
enum class LyricsSource(
    val label: String,
    val detail: String,
    val wordSynced: Boolean,
    val provider: LyricsProvider?,
    val hidden: Boolean = false,
) {
    LYPRIO("Lyprio", "Metrolist's own lyrics service", true, LyricsProvider.LYPRIO),
    BETTER_LYRICS("BetterLyrics", "Apple Music timing, word by word", true, LyricsProvider.BETTERLYRICS),
    LRC_RED("LrcRed", "Apple Music timing, with background vocals", true, LyricsProvider.LRCRED),
    UNISON("Unison", "Community word-synced lyrics", true, LyricsProvider.UNISON),
    LRCLIB("LRCLIB", "Open, line-synced lyrics", false, LyricsProvider.LRCLIB),
    KUGOU("KuGou", "Large catalogue, strong for Asian music", false, LyricsProvider.KUGOU),
    PAXSENIX("Paxsenix", "Musixmatch and Spotify mirrors", true, LyricsProvider.PAXSENIX),
    SIMP_MUSIC("SimpMusic", "SimpMusic's lyrics database", false, LyricsProvider.SIMPMUSIC),
    YOUTUBE_CAPTIONS("YouTube captions", "The video's own subtitles", false, LyricsProvider.YOUTUBESUBTITLE),
    YOUTUBE_MUSIC("YouTube Music", "Plain lyrics from YouTube Music", false, LyricsProvider.YOUTUBE),
    USER("Your edit", "Lyrics you wrote or corrected", false, LyricsProvider.USER, hidden = true),
    ;

    companion object {
        val offered: List<LyricsSource> = entries.filterNot { it.hidden }

        fun of(provider: LyricsProvider): LyricsSource? = entries.firstOrNull { it.provider == provider }

        /** Metrolist reports a provider by enum name or by its display name; either finds the source. */
        fun fromProviderName(name: String): LyricsSource? {
            val key = name.filter(Char::isLetterOrDigit).lowercase()
            return entries.firstOrNull { s ->
                s.provider?.name?.lowercase() == key || s.label.filter(Char::isLetterOrDigit).lowercase() == key
            } ?: runCatching { LyricsProvider.valueOf(name.uppercase()) }.getOrNull()?.let(::of)
        }

        fun ordered(saved: List<LyricsSource>): List<LyricsSource> {
            val result = saved.filter { it in offered }.distinct().toMutableList()
            offered.forEach { if (it !in result) result += it }
            return result
        }
    }
}

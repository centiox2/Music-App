package com.metrolist.shared.ui.components.lyrics

import com.metrolist.shared.model.LyricsEntry

// Metrolist's selection-to-text for sharing lyrics (from LyricsImage.kt).

internal const val LYRICS_SHARE_LINE_LIMIT = 5

internal fun toggleLyricsShareLine(
    selected: Set<Int>,
    index: Int,
): Set<Int> =
    when {
        index in selected -> selected - index
        selected.size < LYRICS_SHARE_LINE_LIMIT -> selected + index
        else -> selected
    }

internal fun selectedLyricsText(
    lyrics: List<LyricsEntry>,
    selected: Set<Int>,
): String =
    selected
        .sorted()
        .mapNotNull { index ->
            lyrics.getOrNull(index)?.let { entry ->
                val mainText = entry.text.takeIf { !entry.isBackground && it.isNotBlank() }
                val backgroundText =
                    listOfNotNull(
                        entry.text
                            .takeIf { entry.isBackground && it.isNotBlank() }
                            ?.trim()
                            ?.removeSurrounding("(", ")"),
                        entry.backgroundText
                            ?.takeIf(String::isNotBlank)
                            ?.trim()
                            ?.removeSurrounding("(", ")"),
                        entry.words?.backgroundText(),
                    ).distinctBy(::normalizeBackgroundText)
                        .joinToString(" ")
                        .takeIf(String::isNotBlank)
                listOfNotNull(mainText, backgroundText?.let { "($it)" }).joinToString(" ").takeIf(String::isNotBlank)
            }
        }.joinToString("\n")


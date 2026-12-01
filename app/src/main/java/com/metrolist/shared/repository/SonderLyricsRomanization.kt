/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * The romanization half of Metrolist's LyricsRepository.enrichLyricsEntries: each line (and,
 * where the source has word timing, each word) written in Latin letters by glyphmind, with its
 * dictionaries fetched the first time a language needs them. Translation is Sonder's own.
 */
package com.metrolist.shared.repository

import com.metrolist.shared.api.lyrics.romanizer.LyricsRomanizer
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object SonderLyricsRomanization {
    fun enabledLanguages(): Set<String> =
        Settings.shared.lyricsRomanizeLanguages
            .split(',')
            .mapNotNull { part ->
                val pieces = part.split(':', limit = 2)
                pieces.getOrNull(0)?.takeIf { pieces.getOrNull(1)?.toBooleanStrictOrNull() ?: false }
            }.toSet()

    suspend fun romanize(entries: List<LyricsEntry>): List<LyricsEntry> {
        if (entries.isEmpty() || !Settings.shared.isLyricsRomanizationActive) return entries
        val enabledLanguages = enabledLanguages()
        if (enabledLanguages.isEmpty()) return entries
        val nonEmpty =
            entries.mapIndexedNotNull { index, entry ->
                if (entry.text.isNotBlank() || !entry.words.isNullOrEmpty() || !entry.backgroundText.isNullOrBlank()) index to entry else null
            }
        if (nonEmpty.isEmpty()) return entries
        val sourceLines = nonEmpty.map { (_, entry) -> translationSourceLine(entry) }
        val detectionText = romanizationDetectionText(entries)
        if (nonEmpty.any { (index, _) -> needsDictionaryPreparation(entries[index], true) }) {
            LyricsRomanizer.prepareDictionariesIfNeeded(detectionText, enabledLanguages)
        }
        val fullText = sourceLines.joinToString("\n")
        val romanized =
            withContext(Dispatchers.Default) {
                val context = currentCoroutineContext()
                val out = entries.toMutableList()
                nonEmpty.forEachIndexed { i, (index, entry) ->
                    context.ensureActive()
                    if (!out[index].romanizedText.isNullOrBlank()) return@forEachIndexed
                    val line = sourceLines[i]
                    if (!entry.words.isNullOrEmpty()) {
                        val wordRoman =
                            runCatching {
                                LyricsRomanizer.romanizeWords(fullText, line, entry.words, enabledLanguages, Settings.shared.lyricsRomanizeCyrillicByLine)
                            }.getOrNull()
                        if (wordRoman != null) {
                            val words = wordRoman.second
                            val text =
                                words.filter { !it.isBackground }
                                    .joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
                                    .trim()
                                    .ifBlank { wordRoman.first }
                            out[index] = out[index].copy(romanizedText = text, romanizedWords = words)
                        }
                    } else {
                        val roman =
                            runCatching {
                                LyricsRomanizer.romanize(fullText, line, enabledLanguages, Settings.shared.lyricsRomanizeCyrillicByLine)
                            }.getOrNull()
                        if (!roman.isNullOrBlank()) out[index] = out[index].copy(romanizedText = roman)
                    }
                }
                out
            }
        if (romanized.none { !it.romanizedText.isNullOrBlank() }) return romanized
        return withContext(Dispatchers.Default) { romanized.map { it.withAlignedRomanizedWords() } }
    }
}

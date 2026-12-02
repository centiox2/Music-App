package com.metrolist.shared.repository

import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.api.lyrics.lyricsTimingKind
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.WordTimestamp
import com.metrolist.shared.api.lyrics.romanizer.LyricsRomanizer
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsTimingKind
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.model.LyricsWithProvider as LyricsWithProviderModel

// From Metrolist's LyricsRepository: how one provider's answer is weighed against another's.

private val VIDEO_SPECIFIC_LYRICS_PROVIDERS =
    listOf(LyricsProvider.YOUTUBESUBTITLE, LyricsProvider.YOUTUBE, LyricsProvider.SIMPMUSIC)


private fun configuredLyricsProviders(): List<LyricsProvider> =
    LyricsProvider.preferredProvidersForFetch(
        LyricsProvider.parseUserOrderFromStoredCsv(Settings.shared.lyricsProviderOrder),
        LyricsProvider.parseEnabledFromStoredCsv(Settings.shared.lyricsEnabledProviders),
        Settings.shared.lyricsYoutubeCaptionsEnabled,
    )

private fun providerPriority(
    provider: String,
    providers: List<LyricsProvider>,
): Int =
    providers
        .indexOf(
            if (provider == "YouTube Subtitle") {
                LyricsProvider.YOUTUBESUBTITLE
            } else {
                LyricsProvider.parseTokenFromSettings(provider.substringBefore('/'))
            },
        ).takeIf { it >= 0 } ?: Int.MAX_VALUE

internal fun prefersLyrics(
    candidate: LyricsWithProviderModel,
    current: LyricsWithProviderModel,
    providers: List<LyricsProvider> = configuredLyricsProviders(),
    preferWordSynced: Boolean = false,
): Boolean {
    if (candidate.provider == USER_LYRICS_PROVIDER && current.provider != USER_LYRICS_PROVIDER) return true
    if (current.provider == USER_LYRICS_PROVIDER && candidate.provider != USER_LYRICS_PROVIDER) return false
    val candidateTiming = lyricsTimingKind(LyricsUtils.parseLyrics(candidate.lyrics))
    val currentTiming = lyricsTimingKind(LyricsUtils.parseLyrics(current.lyrics))
    if (preferWordSynced && candidateTiming != currentTiming) return candidateTiming > currentTiming
    if ((candidateTiming == LyricsTimingKind.UNSYNCED) != (currentTiming == LyricsTimingKind.UNSYNCED)) {
        return candidateTiming != LyricsTimingKind.UNSYNCED
    }
    val candidatePriority = providerPriority(candidate.provider, providers)
    val currentPriority = providerPriority(current.provider, providers)
    if (candidatePriority != currentPriority) return candidatePriority < currentPriority
    return candidateTiming > currentTiming
}

const val USER_LYRICS_PROVIDER = "User"

const val LOCAL_LYRICS_PROVIDER = "METROLIST_LOCAL"

fun isLocalLyricsProvider(provider: String?): Boolean =
    provider == USER_LYRICS_PROVIDER || provider == LOCAL_LYRICS_PROVIDER || provider == "Local"


internal fun usableProviderLyrics(entries: List<LyricsEntry>): Boolean {
    val text = entries.map { it.text.trim() }.filter(String::isNotBlank)
    return text.isNotEmpty() && !text.all { PLACEHOLDER_LYRIC.matches(it) }
}

private val PLACEHOLDER_LYRIC = Regex("(?:test|sample|placeholder) (?:line|lyrics?)(?: \\d+)?[.!]?", RegexOption.IGNORE_CASE)

// From Metrolist's LyricsRepository: the romanization helpers.

internal fun translationSourceLine(entry: LyricsEntry): String {
    if (entry.isBackground) return ""
    return entry.words
        ?.filterNot(WordTimestamp::isBackground)
        ?.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
        ?.trim()
        ?: entry.text
}

internal fun translationSourceWords(entry: LyricsEntry): List<String>? =
    entry.words
        ?.filter { !entry.isBackground && !it.isBackground }
        ?.map(WordTimestamp::text)

internal fun backgroundTranslationSourceLine(entry: LyricsEntry): String =
    if (entry.isBackground) {
        ""
    } else {
        entry.words
            ?.filter(WordTimestamp::isBackground)
            ?.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: entry.backgroundText.orEmpty()
    }

internal fun romanizedWordText(words: List<WordTimestamp>?): String? =
    words
        ?.filterNot(WordTimestamp::isBackground)
        ?.joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
        ?.trim()
        ?.takeIf(String::isNotBlank)

internal fun hasCompleteRomanizedWords(entry: LyricsEntry): Boolean {
    val romanizedWords = entry.romanizedWords ?: return false
    if (romanizedWordText(romanizedWords) == null || romanizedWords.any { it.text.isBlank() }) return false
    return entry.words?.let { romanizedWords.size >= it.size } ?: true
}

internal fun needsLocalRomanizationOrAlignment(entry: LyricsEntry): Boolean =
    !hasCompleteRomanizedWords(entry) &&
        (entry.romanizedText.isNullOrBlank() || !entry.words.isNullOrEmpty())

internal fun needsRomanizedWordAlignment(entry: LyricsEntry): Boolean =
    !entry.isBackground &&
        !hasCompleteRomanizedWords(entry) &&
        !entry.romanizedText.isNullOrBlank() &&
        entry.romanizedText != entry.text &&
        !entry.words.isNullOrEmpty()

internal fun needsDictionaryPreparation(
    entry: LyricsEntry,
    romanizationEnabled: Boolean,
): Boolean = romanizationEnabled && needsLocalRomanizationOrAlignment(entry)

internal fun mergeRomanizedWords(
    entry: LyricsEntry,
    generated: List<WordTimestamp>,
): List<WordTimestamp> {
    val existing = entry.romanizedWords ?: return generated
    if (existing.size > generated.size) {
        return if (hasCompleteRomanizedWords(entry)) existing else generated
    }
    val isAlignedPrefix =
        existing.indices.all { index ->
            val source = entry.words?.getOrNull(index) ?: return@all false
            existing[index].isBackground == source.isBackground &&
                existing[index].startTime >= source.startTime &&
                existing[index].endTime <= source.endTime
        }
    if (!isAlignedPrefix) return generated
    return generated.mapIndexed { index, word ->
        existing.getOrNull(index)?.takeIf { it.text.isNotBlank() } ?: word
    }
}

internal fun romanizationDetectionText(entries: List<LyricsEntry>): String =
    entries.joinToString("\n") { entry ->
        entry.text + entry.words.orEmpty().joinToString("") { it.text }
    }

internal fun alignRomanizedWords(
    entry: LyricsEntry,
    romanizedLine: String,
    aiWords: List<String>?,
): List<WordTimestamp>? {
    val words = entry.words ?: return null
    val includedIndices = words.indices.filter { !entry.isBackground && !words[it].isBackground }
    if (includedIndices.isEmpty()) return words
    val includedWords = includedIndices.map(words::get)
    val guides =
        if (aiWords?.size == includedWords.size) {
            aiWords.map(LyricsRomanizer::stripAccents)
        } else {
            includedWords.map { LyricsRomanizer.romanizeIsolatedWord(it.text) }
        }
    val aligned = LyricsRomanizer.alignRomanizationAnchors(romanizedLine, guides, includedWords)
    val result = words.toMutableList()
    includedIndices.forEachIndexed { index, originalIndex ->
        result[originalIndex] = words[originalIndex].copy(text = aligned.getOrNull(index)?.takeIf(String::isNotBlank) ?: guides[index])
    }
    return result
}

internal fun LyricsEntry.withAlignedRomanizedWords(): LyricsEntry {
    if (!needsRomanizedWordAlignment(this)) return this
    val romanizedLine = romanizedText ?: return this
    return alignRomanizedWords(this, romanizedLine, null)?.let { copy(romanizedWords = mergeRomanizedWords(this, it)) } ?: this
}

internal fun needsDictionaryForAiAlignment(
    nonEmpty: List<Pair<Int, LyricsEntry>>,
    romanizedLines: List<String>?,
    romanizedWordsPerLine: List<List<String>?>?,
): Boolean =
    nonEmpty.indices.any { translationIndex ->
        val entry = nonEmpty[translationIndex].second
        val wordCount = entry.words.orEmpty().count { !entry.isBackground && !it.isBackground }
        val romanized = romanizedLines?.getOrNull(translationIndex)
        val aiWords = romanizedWordsPerLine?.getOrNull(translationIndex)
        !romanized.isNullOrBlank() &&
            wordCount > 0 &&
            !hasCompleteRomanizedWords(entry) &&
            aiWords?.size != wordCount
    }

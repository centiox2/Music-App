/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 *
 * Metrolist's LyricsRepository.enrichLyricsEntries and its translation cache, ported whole: AI,
 * DeepL and Google translation (with per-line language detection), the romanization that goes
 * with them, and the cache that keeps a song's translation per language, mode and setup.
 * Metrolist keeps that cache in its lyrics table; Sonder keeps a small file per song
 * ([SonderTranslationCache]).
 */
package com.metrolist.shared.repository

import com.metrolist.shared.api.lyrics.AiProviderPresets
import com.metrolist.shared.api.lyrics.LyprioLyricsProvider
import com.metrolist.shared.api.lyrics.LyricsAiResult
import com.metrolist.shared.api.lyrics.LyricsFetcher
import com.metrolist.shared.api.lyrics.LyricsTranslationFailure
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.api.lyrics.YouTubeLyricsApi
import com.metrolist.shared.api.lyrics.YouTubeLyricsProvider
import com.metrolist.shared.api.lyrics.YouTubeSubtitleLyricsProvider
import com.metrolist.shared.api.lyrics.YouTubeTranscriptCue
import com.metrolist.shared.api.lyrics.lyricsTimingKind
import com.metrolist.shared.api.lyrics.lyricsTranslationFailure
import com.metrolist.shared.api.lyrics.lyricsTranslationLanguageMatches
import com.metrolist.shared.api.lyrics.lyricsTranslationTargetLanguage
import com.metrolist.shared.api.lyrics.retryLyricsTranslation
import com.metrolist.shared.api.lyrics.romanizer.LyricsRomanizer
import com.metrolist.shared.api.lyrics.romanizer.prepareRomanizationDictionaries
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import com.metrolist.shared.model.LyricsTimingKind
import com.metrolist.shared.model.LyricsTranslationProgress
import com.metrolist.shared.model.LyricsWithProvider as LyricsWithProviderModel
import com.metrolist.shared.model.MlxDocument
import com.metrolist.shared.model.MlxSong
import com.metrolist.shared.model.WordTimestamp
import com.metrolist.shared.model.lyricsProviderLabel
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.utils.systemCountryCode
import com.metrolist.shared.youtube.playback.PlaybackEventKind
import com.metrolist.shared.youtube.playback.PlaybackEventLog
import io.ktor.http.Url
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.metrolist.shared.api.lyrics.AiModelCatalog
import com.metrolist.shared.api.lyrics.LyricsTranslationClient

class SonderLyricsEnrichment(
    private val lyricsTranslationClient: LyricsTranslationClient,
    private val aiModelCatalog: AiModelCatalog? = null,
    private val isOnline: () -> Boolean = { true },
    private val prepareDictionaries: suspend (String, Set<String>) -> Boolean = ::prepareRomanizationDictionaries,
) {
    private val translationLocksGuard = Mutex()
    private val translationLocks = linkedMapOf<String, Mutex>()

    suspend fun enrichLyricsEntries(
        videoId: String,
        entries: List<LyricsEntry>,
        forceAiTranslation: Boolean = false,
        allowRemoteTranslation: Boolean = true,
        onDictionaryPreparation: suspend () -> Unit = {},
        onTranslationProgress: suspend (LyricsTranslationProgress) -> Unit = {},
        onTranslationFailure: suspend (LyricsTranslationFailure) -> Unit = {},
    ): List<LyricsEntry> {
        if (entries.isEmpty()) return entries
        val targetLanguage = lyricsTranslationTargetLanguage()
        val translationStyle = Settings.shared.lyricsAiTranslationMode
        val preserveUserTranslations =
            entries.any { !it.translatedText.isNullOrBlank() || !it.backgroundTranslatedText.isNullOrBlank() } &&
                com.music.bitchord.data.UserLyrics.has(SonderLyricsRepository.context, videoId)
        var enriched =
            entries.map { entry ->
                if (preserveUserTranslations ||
                    (
                        entry.translationMode == translationStyle &&
                            lyricsTranslationLanguageMatches(entry.translationLanguage.orEmpty(), targetLanguage)
                    )
                ) {
                    entry
                } else {
                    entry.copy(translatedText = null, backgroundTranslatedText = null)
                }
            }
        val nonEmpty =
            enriched.mapIndexedNotNull { index, entry ->
                if (entry.text.isNotBlank() ||
                    !entry.words.isNullOrEmpty() || !entry.backgroundText.isNullOrBlank()
                ) {
                    index to entry
                } else {
                    null
                }
            }
        if (nonEmpty.isEmpty()) return enriched

        val sourceLines = nonEmpty.map { (_, entry) -> translationSourceLine(entry) }
        val dictionaryDetectionText = romanizationDetectionText(entries)
        val enabledLanguages =
            Settings.shared.lyricsRomanizeLanguages
                .split(',')
                .mapNotNull { part ->
                    val pieces = part.split(':', limit = 2)
                    pieces.getOrNull(0)?.takeIf { pieces.getOrNull(1)?.toBooleanStrictOrNull() ?: false }
                }.toSet()
        val prepareDictionary: suspend () -> Boolean = {
            onDictionaryPreparation()
            prepareDictionaries(dictionaryDetectionText, enabledLanguages)
        }
        val romanizationEnabled = Settings.shared.isLyricsRomanizationActive
        val backgroundSources =
            if (translationStyle == "Romanized") {
                emptyList()
            } else {
                nonEmpty.mapNotNull { (index, entry) ->
                    backgroundTranslationSourceLine(entry).takeIf(String::isNotBlank)?.let { index to it }
                }
            }
        val separateVocals =
            translationStyle != "Romanized" &&
                (backgroundSources.isNotEmpty() || nonEmpty.any { it.second.isBackground })
        val translationLines =
            nonEmpty.map { (_, entry) ->
                if (separateVocals && entry.isBackground) entry.text else translationSourceLine(entry)
            } + backgroundSources.map { it.second }
        val sourceWordsPerLine = nonEmpty.map { (_, entry) -> translationSourceWords(entry) } + backgroundSources.map { null }
        val sourceHash = translationLines.joinToString("\n").hashCode().toString()
        val skipLanguageDetection = forceAiTranslation || Settings.shared.lyricsAiActivationMode != "Automatic"
        val remoteTranslationAllowed = allowRemoteTranslation && (isOnline() || isLoopbackAiEndpoint())
        val aiTranslationEnabled = Settings.shared.lyricsAiTranslationEnabled
        val aiTranslationAvailable = aiTranslationEnabled && (hasAiTranslationCredentials() || forceAiTranslation)
        if (aiTranslationAvailable && remoteTranslationAllowed && targetLanguage.isNotBlank() &&
            (forceAiTranslation || Settings.shared.lyricsAiActivationMode != "Manual")
        ) {
            validateSavedAiModels()
        }
        val configKey = buildTranslationConfigKey() + if (translationStyle != "Romanized") "|glyphmind-v1|$skipLanguageDetection" else ""

        if (Settings.shared.lyricsAiTranslationEnabled && targetLanguage.isNotBlank()) {
            val activationMode = Settings.shared.lyricsAiActivationMode
            val cachedTranslation =
                loadCachedTranslation(
                    videoId,
                    targetLanguage,
                    translationStyle,
                    sourceHash,
                    configKey,
                    translationLines,
                    sourceWordsPerLine,
                    allowNotNeeded = !forceAiTranslation,
                )
            val aiResult =
                if (cachedTranslation != null) {
                    cachedTranslation.result
                } else if (!remoteTranslationAllowed || !aiTranslationAvailable || (activationMode == "Manual" && !forceAiTranslation)) {
                    null
                } else {
                    val lockKey = "$videoId|$targetLanguage|$translationStyle|$sourceHash|$configKey"
                    lockFor(lockKey).withLock {
                        val lockedCache =
                            loadCachedTranslation(
                                videoId,
                                targetLanguage,
                                translationStyle,
                                sourceHash,
                                configKey,
                                translationLines,
                                sourceWordsPerLine,
                                allowNotNeeded = !forceAiTranslation,
                            )
                        if (lockedCache != null) {
                            lockedCache.result
                        } else {
                            try {
                                translateAndCache(
                                    videoId = videoId,
                                    sourceLines = translationLines,
                                    sourceWordsPerLine = sourceWordsPerLine,
                                    targetLanguage = targetLanguage,
                                    translationStyle = translationStyle,
                                    sourceHash = sourceHash,
                                    configKey = configKey,
                                    skipLanguageDetection = skipLanguageDetection,
                                    onTranslationProgress = { selected ->
                                        onTranslationProgress(
                                            LyricsTranslationProgress(
                                                lines =
                                                    selected
                                                        .mapNotNull { nonEmpty.getOrNull(it)?.first }
                                                        .filter {
                                                            if (translationStyle == "Romanized") {
                                                                entries[it].romanizedText.isNullOrBlank()
                                                            } else {
                                                                enriched[it].translatedText.isNullOrBlank()
                                                            }
                                                        }.toSet(),
                                                backgroundLines =
                                                    selected
                                                        .mapNotNull { backgroundSources.getOrNull(it - nonEmpty.size)?.first }
                                                        .filter { enriched[it].backgroundTranslatedText.isNullOrBlank() }
                                                        .toSet(),
                                            ),
                                        )
                                    },
                                    onTranslationFailure = onTranslationFailure,
                                )
                            } finally {
                                withContext(NonCancellable) { onTranslationProgress(LyricsTranslationProgress()) }
                            }
                        }
                    }
                }
            if (aiResult != null) {
                val needsDictionaryForAlignment =
                    needsDictionaryForAiAlignment(
                        nonEmpty,
                        aiResult.romanizedLines,
                        aiResult.romanizedWordsPerLine,
                    )
                if (romanizationEnabled && enabledLanguages.isNotEmpty() && needsDictionaryForAlignment) {
                    currentCoroutineContext().ensureActive()
                    LyricsRomanizer.prepareDictionariesIfNeeded(dictionaryDetectionText, enabledLanguages, prepareDictionary)
                }
                enriched =
                    withContext(Dispatchers.Default) {
                        val coroutineContext = currentCoroutineContext()
                        enriched.toMutableList().also { mutable ->
                            nonEmpty.forEachIndexed { translationIndex, (entryIndex, entry) ->
                                coroutineContext.ensureActive()
                                val translated =
                                    aiResult.translatedLines?.getOrNull(translationIndex)?.takeIf {
                                        it.isNotBlank() && it != translationLines[translationIndex] &&
                                            (!preserveUserTranslations || entry.translatedText.isNullOrBlank())
                                    }
                                val romanized = aiResult.romanizedLines?.getOrNull(translationIndex)?.takeIf { it.isNotBlank() }
                                val aiWords = aiResult.romanizedWordsPerLine?.getOrNull(translationIndex)
                                val wordRom =
                                    if (!romanized.isNullOrBlank() && !hasCompleteRomanizedWords(entry)) {
                                        alignRomanizedWords(entry, romanized, aiWords)
                                    } else {
                                        null
                                    }
                                val alignedWords = wordRom?.let { mergeRomanizedWords(entry, it) }
                                val mainRoman =
                                    if (hasCompleteRomanizedWords(entry)) {
                                        romanizedWordText(entry.romanizedWords)
                                    } else {
                                        romanizedWordText(alignedWords)
                                    }
                                mutable[entryIndex] =
                                    entry.copy(
                                        translatedText = translated ?: entry.translatedText,
                                        translationLanguage = if (translated != null) targetLanguage else entry.translationLanguage,
                                        translationMode = if (translated != null) translationStyle else entry.translationMode,
                                        romanizedText =
                                            if (!entry.romanizedText.isNullOrBlank()) {
                                                entry.romanizedText
                                            } else {
                                                (
                                                    mainRoman
                                                        ?: romanized
                                                        ?: entry.romanizedText
                                                )
                                            },
                                        romanizedWords =
                                            if (hasCompleteRomanizedWords(entry)) {
                                                entry.romanizedWords
                                            } else {
                                                alignedWords ?: entry.romanizedWords
                                            },
                                    )
                            }
                            backgroundSources.forEachIndexed { index, (entryIndex, source) ->
                                val entry = mutable[entryIndex]
                                val translated =
                                    aiResult.translatedLines
                                        ?.getOrNull(nonEmpty.size + index)
                                        ?.takeIf {
                                            it.isNotBlank() && it != source &&
                                                (!preserveUserTranslations || entry.backgroundTranslatedText.isNullOrBlank())
                                        }
                                mutable[entryIndex] =
                                    entry.copy(
                                        backgroundTranslatedText = translated ?: entry.backgroundTranslatedText,
                                        translationLanguage = if (translated != null) targetLanguage else entry.translationLanguage,
                                        translationMode = if (translated != null) translationStyle else entry.translationMode,
                                    )
                            }
                        }
                    }
            }
        }

        val needsDictionary =
            nonEmpty.any { (index, _) -> needsDictionaryPreparation(enriched[index], romanizationEnabled) }
        if (enabledLanguages.isNotEmpty() && needsDictionary) {
            currentCoroutineContext().ensureActive()
            LyricsRomanizer.prepareDictionariesIfNeeded(dictionaryDetectionText, enabledLanguages, prepareDictionary)
        }
        if (romanizationEnabled && enabledLanguages.isNotEmpty()) {
            val fullText = sourceLines.joinToString("\n")
            enriched =
                withContext(Dispatchers.Default) {
                    val coroutineContext = currentCoroutineContext()
                    val romanized = enriched.toMutableList()
                    nonEmpty.forEachIndexed { i, (index, entry) ->
                        coroutineContext.ensureActive()
                        if (!romanized[index].romanizedText.isNullOrBlank()) {
                            return@forEachIndexed
                        }
                        if (hasCompleteRomanizedWords(romanized[index])) {
                            romanizedWordText(romanized[index].romanizedWords)?.let { text ->
                                romanized[index] = romanized[index].copy(romanizedText = text)
                                return@forEachIndexed
                            }
                        }
                        val lineToRomanize = sourceLines[i]
                        if (!entry.words.isNullOrEmpty()) {
                            val wordRoman =
                                LyricsRomanizer.romanizeWords(
                                    fullText = fullText,
                                    line = lineToRomanize,
                                    words = entry.words,
                                    enabledLanguages = enabledLanguages,
                                    cyrillicByLine = Settings.shared.lyricsRomanizeCyrillicByLine,
                                )
                            if (wordRoman != null) {
                                val romanizedWords = mergeRomanizedWords(romanized[index], wordRoman.second)
                                val mainRomanText =
                                    romanizedWords
                                        .filter { !it.isBackground }
                                        .joinToString("") { it.text + if (it.hasTrailingSpace) " " else "" }
                                        .trim()
                                        .ifBlank { wordRoman.first }
                                romanized[index] =
                                    romanized[index].copy(
                                        romanizedText = mainRomanText,
                                        romanizedWords = romanizedWords,
                                    )
                            }
                        } else {
                            val roman =
                                LyricsRomanizer.romanize(
                                    fullText = fullText,
                                    line = lineToRomanize,
                                    enabledLanguages = enabledLanguages,
                                    cyrillicByLine = Settings.shared.lyricsRomanizeCyrillicByLine,
                                )
                            if (!roman.isNullOrBlank()) {
                                romanized[index] = romanized[index].copy(romanizedText = roman)
                            }
                        }
                    }
                    romanized
                }
        }

        if (enriched.none { !it.romanizedText.isNullOrBlank() }) return enriched
        return withContext(Dispatchers.Default) { enriched.map { it.withAlignedRomanizedWords() } }
    }

    private suspend fun lockFor(key: String): Mutex =
        translationLocksGuard.withLock {
            translationLocks.getOrPut(key) {
                if (translationLocks.size >= 20) {
                    translationLocks.entries
                        .firstOrNull { !it.value.isLocked }
                        ?.let { translationLocks.remove(it.key) }
                }
                Mutex()
            }
        }

    private suspend fun validateSavedAiModels() {
        val catalog = aiModelCatalog ?: return
        val settings = Settings.shared
        val provider = settings.lyricsAiProvider
        val preset = AiProviderPresets.find(provider) ?: return
        val (apiKey, baseUrl) = settings.lyricsAiCredentials(provider)
        val model = settings.lyricsAiModel
        val validated = catalog.validatedModel(preset, apiKey, baseUrl, model, freeOnly = preset.keyless && apiKey.isBlank())
        if (settings.lyricsAiProvider == provider && settings.lyricsAiCredentials(provider) == (apiKey to baseUrl)) {
            if (settings.lyricsAiModel == model) settings.lyricsAiModel = validated
        }
    }

    private suspend fun loadCachedTranslation(
        videoId: String,
        targetLanguage: String,
        translationStyle: String,
        sourceHash: String,
        configKey: String,
        sourceLines: List<String>,
        sourceWordsPerLine: List<List<String>?>,
        allowNotNeeded: Boolean,
    ): CachedLyricsTranslation? {
        val entity = SonderTranslationCache.read(videoId) ?: return null
        return readCachedTranslation(
            entity,
            targetLanguage,
            translationStyle,
            sourceHash,
            configKey,
            sourceLines,
            sourceWordsPerLine,
            allowNotNeeded = allowNotNeeded,
        )
    }

    internal fun readCachedTranslation(
        entity: SonderTranslationCache.Entry,
        targetLanguage: String,
        translationStyle: String,
        sourceHash: String,
        configKey: String,
        sourceLines: List<String>? = null,
        sourceWordsPerLine: List<List<String>?>? = null,
        allowNotNeeded: Boolean = true,
    ): CachedLyricsTranslation? {
        val configMatches =
            entity.translationConfigKey == configKey ||
                (
                    !entity.translationNotNeeded && entity.translationConfigKey.let { storedKey ->
                        completedTranslationConfigKeys(configKey).any { key ->
                            storedKey.split('|').filterIndexed { index, _ -> index != 4 } ==
                                key.split('|').filterIndexed { index, _ -> index != 4 }
                        }
                    } == true
                )
        val valid =
            entity.translationLanguage == targetLanguage &&
                entity.translationMode == translationStyle &&
                entity.translationSourceHash == sourceHash &&
                configMatches
        if (!valid) return null
        if (entity.translationNotNeeded) return CachedLyricsTranslation(null).takeIf { allowNotNeeded }
        val result = decodeCachedTranslation(entity.translatedLyrics) ?: return null
        if (sourceLines != null && !isAlignedCachedResult(result, translationStyle, sourceLines, sourceWordsPerLine)) return null
        return CachedLyricsTranslation(result)
    }

    // The toggle can stay on after the key is cleared, or arrive enabled from migrated settings. Attempting anyway
    // sends a request for every song and reports the same failure each time, so require a usable provider first. A
    // manual request bypasses this check so the setup error stays visible.
    private fun hasAiTranslationCredentials(): Boolean {
        val settings = Settings.shared
        val provider = settings.lyricsAiProvider
        if (provider == "DeepL") return settings.lyricsDeepLApiKey.isNotBlank()
        if (provider == "DeepL (keyless)" || provider == "Google Translate") return true
        val (apiKey, _) = settings.lyricsAiCredentials(provider)
        return apiKey.isNotBlank() || AiProviderPresets.find(provider)?.keyless == true
    }

    // A model served on this machine stays reachable without a network.
    private fun isLoopbackAiEndpoint(): Boolean {
        val baseUrl = Settings.shared.lyricsAiCredentials(Settings.shared.lyricsAiProvider).second
        val host = runCatching { Url(baseUrl).host }.getOrNull() ?: return false
        return host == "localhost" || host == "::1" || host == "[::1]" || host.startsWith("127.")
    }

    private suspend fun translateAndCache(
        videoId: String,
        sourceLines: List<String>,
        sourceWordsPerLine: List<List<String>?>,
        targetLanguage: String,
        translationStyle: String,
        sourceHash: String,
        configKey: String,
        skipLanguageDetection: Boolean,
        onTranslationProgress: suspend (List<Int>) -> Unit,
        onTranslationFailure: suspend (LyricsTranslationFailure) -> Unit,
    ): LyricsAiResult? {
        val provider = Settings.shared.lyricsAiProvider
        val (apiKey, baseUrl) = Settings.shared.lyricsAiCredentials(provider)

        suspend fun failed(
            stage: String,
            error: Throwable,
        ) {
            val failure = error.lyricsTranslationFailure()
            PlaybackEventLog.warn(
                PlaybackEventKind.OTHER,
                "AI lyrics processing failed.",
                videoId = videoId,
                details =
                    mapOf(
                        "stage" to stage,
                        "provider" to provider,
                        "model" to Settings.shared.lyricsAiModel,
                        "failure" to failure.name,
                        "errorType" to error::class.simpleName.orEmpty(),
                        "inputLines" to sourceLines.size.toString(),
                    ),
            )
            onTranslationFailure(failure)
        }
        val detectPerLine = translationStyle != "Romanized"
        val needed =
            when {
                skipLanguageDetection -> {
                    sourceLines.map(String::isNotBlank)
                }

                detectPerLine -> {
                    retryLyricsTranslation {
                        lyricsTranslationClient
                            .shouldTranslateLyricsLines(
                                lines = sourceLines,
                                targetLanguage = targetLanguage,
                            )
                    }.getOrElse { error ->
                        if (error is CancellationException) throw error
                        failed("detection", error)
                        return null
                    }
                }

                else -> {
                    val shouldTranslate =
                        retryLyricsTranslation {
                            lyricsTranslationClient
                                .shouldTranslateLyrics(
                                    lines = sourceLines,
                                    targetLanguage = targetLanguage,
                                )
                        }.getOrElse { error ->
                            if (error is CancellationException) throw error
                            failed("detection", error)
                            return null
                        }
                    sourceLines.map { shouldTranslate && it.isNotBlank() }
                }
            }
        val selected = if (detectPerLine) sourceLines.indices.filter { needed[it] } else sourceLines.indices.toList()
        if (needed.none { it }) {
            updateTranslationCache(videoId, LyricsAiResult(), targetLanguage, translationStyle, sourceHash, configKey, notNeeded = true)
            return null
        }

        onTranslationProgress(selected)
        val aiResult =
            retryLyricsTranslation {
                lyricsTranslationClient
                    .translateLyricsLines(
                        lines = selected.map { sourceLines[it] },
                        provider = provider,
                        targetLanguage = targetLanguage,
                        mode = translationStyle,
                        apiKey = apiKey,
                        baseUrl = baseUrl,
                        model = Settings.shared.lyricsAiModel,
                        systemPrompt = Settings.shared.lyricsAiSystemPrompt,
                        deepLApiKey = Settings.shared.lyricsDeepLApiKey,
                        deepLFormality = Settings.shared.lyricsDeepLFormality,
                        wordsPerLine = selected.map { sourceWordsPerLine[it] },
                        preserveTargetLanguage = !skipLanguageDetection,
                    )
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                failed("translation", error)
                return null
            }
        onTranslationProgress(emptyList())
        if (!detectPerLine) {
            updateTranslationCache(videoId, aiResult, targetLanguage, translationStyle, sourceHash, configKey, notNeeded = false)
            return aiResult
        }
        if (!isAlignedCachedResult(aiResult, translationStyle, selected.map { sourceLines[it] }, selected.map { sourceWordsPerLine[it] })) {
            onTranslationFailure(LyricsTranslationFailure.INVALID_RESPONSE)
            return null
        }
        val positions = selected.withIndex().associate { it.value to it.index }
        val aligned =
            LyricsAiResult(
                translatedLines =
                    aiResult.translatedLines?.let { lines ->
                        sourceLines.mapIndexed { index, source -> positions[index]?.let { lines[it] } ?: source }
                    },
                romanizedLines =
                    aiResult.romanizedLines?.let { lines ->
                        sourceLines.mapIndexed { index, source -> positions[index]?.let { lines[it] } ?: source }
                    },
                romanizedWordsPerLine =
                    aiResult.romanizedWordsPerLine?.let { words ->
                        sourceLines.indices.map { index -> positions[index]?.let { words.getOrNull(it) } }
                    },
            )
        updateTranslationCache(videoId, aligned, targetLanguage, translationStyle, sourceHash, configKey, notNeeded = false)
        return aligned
    }

    private suspend fun updateTranslationCache(
        videoId: String,
        result: LyricsAiResult,
        targetLanguage: String,
        translationStyle: String,
        sourceHash: String,
        configKey: String,
        notNeeded: Boolean,
    ) {
        val current = SonderTranslationCache.read(videoId) ?: SonderTranslationCache.Entry()
        val serialized =
            if (notNeeded) {
                ""
            } else {
                SYNCED_TRANSLATION_PREFIX +
                    buildJsonObject {
                        put("lines", JsonArray((result.translatedLines ?: emptyList()).map { JsonPrimitive(it) }))
                        if (!result.romanizedLines.isNullOrEmpty()) {
                            put("romanizedLines", JsonArray(result.romanizedLines.map { JsonPrimitive(it) }))
                        }
                        if (!result.romanizedWordsPerLine.isNullOrEmpty()) {
                            put(
                                "romanizedWordsPerLine",
                                JsonArray(
                                    result.romanizedWordsPerLine.map { words ->
                                        words?.let { JsonArray(it.map(::JsonPrimitive)) } ?: JsonNull
                                    },
                                ),
                            )
                        }
                    }.toString()
            }
        SonderTranslationCache.write(
            videoId,
            current.copy(
                translatedLyrics = serialized,
                translationLanguage = targetLanguage,
                translationMode = translationStyle,
                translationSourceHash = sourceHash,
                translationConfigKey = configKey,
                translationNotNeeded = notNeeded,
            ),
        )
    }

    private fun completedTranslationConfigKeys(configKey: String): List<String> {
        // Detection policy changes invalidate negative decisions, not completed translations.
        val baseKey =
            configKey
                .removeSuffix(
                    "|glyphmind-v1|false",
                ).removeSuffix("|glyphmind-v1|true")
                .removeSuffix("|passages-v1|false")
                .removeSuffix("|passages-v1|true")
        val keys =
            if (baseKey != configKey) {
                listOf(
                    baseKey,
                    "$baseKey|glyphmind-v1|false",
                    "$baseKey|glyphmind-v1|true",
                    "$baseKey|passages-v1|false",
                    "$baseKey|passages-v1|true",
                    "$baseKey|vocals-v1|false",
                    "$baseKey|vocals-v1|true",
                )
            } else {
                listOf(configKey)
            }
        return keys.flatMap { key ->
            listOf(key) +
                LEGACY_AI_TRANSLATION_CACHE_VERSIONS.map { version ->
                    key.replaceFirst("$AI_TRANSLATION_CACHE_VERSION|", "$version|")
                }
        }
    }

    internal fun buildTranslationConfigKey(): String =
        listOf(
            AI_TRANSLATION_CACHE_VERSION,
            Settings.shared.lyricsAiProvider,
            Settings.shared.lyricsAiCredentials(Settings.shared.lyricsAiProvider).second,
            Settings.shared.lyricsAiModel,
            "glyphmind-0.1.0",
            Settings.shared.lyricsAiSystemPrompt
                .hashCode()
                .toString(),
            Settings.shared.lyricsDeepLFormality,
        ).joinToString("|").let { key ->
            if (Settings.shared.lyricsAiProvider.startsWith("DeepL", ignoreCase = true)) {
                val country = Settings.shared.contentCountry.takeUnless { it == GlobalYouTube.SYSTEM } ?: systemCountryCode()
                "$key|$country"
            } else {
                key
            }
        }

    private fun isAlignedCachedResult(
        result: LyricsAiResult,
        translationStyle: String,
        sourceLines: List<String>,
        sourceWordsPerLine: List<List<String>?>?,
    ): Boolean {
        val outputLines = if (translationStyle == "Romanized") result.romanizedLines else result.translatedLines
        if (outputLines == null || outputLines.size != sourceLines.size) return false
        if (sourceLines.indices.any { sourceLines[it].isBlank() != outputLines[it].isBlank() }) return false
        val outputWords = result.romanizedWordsPerLine ?: return true
        if (outputWords.size != sourceLines.size) return false
        return outputWords.indices.all { index ->
            val sourceWords = sourceWordsPerLine?.getOrNull(index)
            sourceWords.isNullOrEmpty() ||
                (
                    outputWords[index]?.size == sourceWords.size &&
                        sourceWords.indices.all { sourceWords[it].isBlank() == outputWords[index]?.get(it).isNullOrBlank() }
                )
        }
    }

    private fun decodeCachedTranslation(value: String): LyricsAiResult? =
        when {
            value.isBlank() -> {
                null
            }

            value.startsWith(SYNCED_TRANSLATION_PREFIX) -> {
                runCatching {
                    val obj = Json.parseToJsonElement(value.removePrefix(SYNCED_TRANSLATION_PREFIX)).jsonObject
                    val lines = obj["lines"]?.jsonArray?.map { it.jsonPrimitive.contentOrNull.orEmpty() }
                    val romanized =
                        obj["romanizedLines"]?.jsonArray?.map { it.jsonPrimitive.contentOrNull.orEmpty() }
                            ?: obj["romanized_lines"]?.jsonArray?.map { it.jsonPrimitive.contentOrNull.orEmpty() }
                    val romanizedWords =
                        obj["romanizedWordsPerLine"]?.jsonArray?.map { line ->
                            if (line is JsonNull) null else line.jsonArray.map { it.jsonPrimitive.contentOrNull.orEmpty() }
                        }
                    LyricsAiResult(
                        translatedLines = lines,
                        romanizedLines = romanized,
                        romanizedWordsPerLine = romanizedWords,
                    )
                }.getOrNull()
            }

            else -> {
                LyricsAiResult(translatedLines = value.split("\n"))
            }
        }

    private companion object {
        const val AI_TRANSLATION_CACHE_VERSION = "v5"
        val LEGACY_AI_TRANSLATION_CACHE_VERSIONS = listOf("v2", "v3", "v4")
        const val SYNCED_TRANSLATION_PREFIX = "METROLIST_TRANSLATION_V2:"
    }
}

internal data class CachedLyricsTranslation(
    val result: LyricsAiResult?,
)

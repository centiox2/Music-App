package com.metrolist.shared.repository

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The translation part of Metrolist's lyrics table, one small file per song
 * (`filesDir/metrolist_translations/<id>.json`), with the same fields Metrolist keeps.
 */
object SonderTranslationCache {
    @Serializable
    data class Entry(
        val translatedLyrics: String = "",
        val translationLanguage: String = "",
        val translationMode: String = "",
        val translationSourceHash: String = "",
        val translationConfigKey: String = "",
        val translationNotNeeded: Boolean = false,
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private const val MAX_FILES = 3_000

    private fun dir(): File = File(SonderLyricsRepository.context.filesDir, "metrolist_translations").apply { mkdirs() }

    private fun file(videoId: String) = File(dir(), videoId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    fun read(videoId: String): Entry? =
        runCatching { file(videoId).takeIf { it.exists() }?.readText()?.let { json.decodeFromString(Entry.serializer(), it) } }.getOrNull()

    fun write(videoId: String, entry: Entry) {
        runCatching {
            file(videoId).writeText(json.encodeToString(Entry.serializer(), entry))
            val files = dir().listFiles().orEmpty()
            if (files.size > MAX_FILES) files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
        }
    }

    fun clear() {
        dir().listFiles()?.forEach { it.delete() }
    }
}

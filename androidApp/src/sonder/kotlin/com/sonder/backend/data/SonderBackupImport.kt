package com.sonder.backend.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.metrolist.shared.backup.ForeignArtist
import com.metrolist.shared.backup.ForeignLibrary
import com.metrolist.shared.backup.ForeignLibraryFamily
import com.metrolist.shared.backup.ForeignPlay
import com.metrolist.shared.backup.ForeignSong
import com.metrolist.shared.backup.importForeignLibrary
import com.metrolist.shared.db.MusicDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate
import java.time.ZoneId

/**
 * Restores a backup made by Sonder before it moved onto Metrolist ("sonder-backup" JSON): its
 * listening statistics become plays in Metrolist's history, and its play history, search history
 * and Cover Glow settings go back where Sonder keeps them now.
 */
object SonderBackupImport {
    data class Summary(val songs: Int, val plays: Int, val settings: Int)

    private const val FORMAT = "sonder-backup"
    private val json = Json { ignoreUnknownKeys = true }

    /** Whether [uri] holds a Sonder backup, judged from its opening bytes. */
    fun isSonderBackup(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val head = ByteArray(256)
            val n = input.read(head)
            n > 0 && String(head, 0, n).contains("\"$FORMAT\"")
        } ?: false
    }.getOrDefault(false)

    suspend fun import(context: Context, uri: Uri, database: MusicDatabase): Summary = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: error("The backup couldn't be opened")
        val root = json.parseToJsonElement(text).jsonObject
        require(root["format"]?.jsonPrimitive?.contentOrNull == FORMAT) { "Not a Sonder backup" }

        val library = readLibrary(root)
        val summary = database.importForeignLibrary(library)

        root["playHistory"]?.let { PlayHistory.mergeRaw(it.toString()) }
        var settings = 0
        root["glow"]?.jsonObject?.let { settings += restorePrefs(context.getSharedPreferences("cover_glow", Context.MODE_PRIVATE), it) }
        (root["app"]?.jsonObject?.get("search_history") as? JsonObject)?.let { entry ->
            entry.value()?.contentOrNull?.let {
                context.getSharedPreferences("sonder", Context.MODE_PRIVATE).edit().putString("search_history", it).commit()
                settings++
            }
        }
        Summary(summary.songs, summary.plays, settings)
    }

    private fun readLibrary(root: JsonObject): ForeignLibrary {
        val songs = LinkedHashMap<String, ForeignSong>()
        val plays = mutableListOf<ForeignPlay>()
        val zone = ZoneId.systemDefault()
        // Months oldest first, so the newest month's details win for a song.
        val months = root["listening"]?.jsonArray.orEmpty().map { it.jsonObject }
            .sortedBy { it.string("month") }
        for (month in months) {
            val hours = month["hours"]?.jsonArray?.map { it.jsonPrimitive.doubleOrNull ?: 0.0 }.orEmpty()
            for (track in month["tracks"]?.jsonArray.orEmpty().map { it.jsonObject }) {
                val id = track.string("id") ?: continue
                val previous = songs[id]
                songs[id] = ForeignSong(
                    id = id,
                    title = track.string("title") ?: previous?.title ?: continue,
                    artists = track.string("artist")?.let { listOf(ForeignArtist(track.string("artistId"), it)) } ?: previous?.artists.orEmpty(),
                    albumId = track.string("albumId") ?: previous?.albumId,
                    albumName = track.string("album") ?: previous?.albumName,
                    thumbnailUrl = track.string("art") ?: previous?.thumbnailUrl,
                    totalPlayTimeMs = (previous?.totalPlayTimeMs ?: 0L) + (track["ms"]?.jsonPrimitive?.longOrNull ?: 0L),
                )
                // Sonder kept each song's listening as a count and a time per day. Each play
                // becomes one entry; its hour follows how that month's listening fell across
                // the day, so the hour chart reads as it did.
                for ((day, value) in track["days"]?.jsonObject.orEmpty()) {
                    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: continue
                    val o = value.jsonObject
                    val count = o["plays"]?.jsonPrimitive?.intOrNull ?: 0
                    if (count <= 0) continue
                    val ms = o["ms"]?.jsonPrimitive?.longOrNull ?: 0L
                    repeat(count) { k ->
                        val seed = stableFraction("$id|$day|$k")
                        val hour = hourFor(hours, seed)
                        val minute = (stableFraction("$id|$day|$k|m") * 60).toInt().coerceIn(0, 59)
                        val at = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
                        plays += ForeignPlay(id, at, ms / count)
                    }
                }
            }
        }
        // The recent plays carry what the statistics didn't: duration and the video flag.
        root["playHistory"]?.jsonArray.orEmpty().map { it.jsonObject }.forEach { e ->
            val id = e.string("videoId") ?: return@forEach
            val song = songs[id] ?: ForeignSong(
                id = id,
                title = e.string("title") ?: return@forEach,
                artists = e.string("artist")?.let { listOf(ForeignArtist(e.string("artistId"), it)) }.orEmpty(),
                albumId = e.string("albumId"),
                albumName = e.string("albumName"),
                thumbnailUrl = e.string("thumb"),
            )
            songs[id] = song.copy(
                durationSeconds = song.durationSeconds ?: e.string("duration")?.let(::durationSeconds),
                isVideo = e["isVideo"]?.jsonPrimitive?.booleanOrNull ?: song.isVideo,
            )
        }
        return ForeignLibrary(ForeignLibraryFamily.SONDER, songs.values.toList(), emptyList(), plays, emptyList(), emptyList())
    }

    /** Writes a backup section's typed values ({"t": "b"|"i"|"l"|"f"|"s", "v": …}) back to [prefs]. */
    private fun restorePrefs(prefs: SharedPreferences, section: JsonObject): Int {
        val edit = prefs.edit()
        var n = 0
        for ((key, entry) in section) {
            val o = entry as? JsonObject ?: continue
            val v = o.value() ?: continue
            when (o["t"]?.jsonPrimitive?.contentOrNull) {
                "b" -> v.booleanOrNull?.let { edit.putBoolean(key, it) }
                "i" -> v.intOrNull?.let { edit.putInt(key, it) }
                "l" -> v.longOrNull?.let { edit.putLong(key, it) }
                "f" -> v.doubleOrNull?.let { edit.putFloat(key, it.toFloat()) }
                "s" -> v.contentOrNull?.let { edit.putString(key, it) }
                else -> null
            } ?: continue
            n++
        }
        edit.commit()
        return n
    }

    private fun JsonObject.value(): JsonPrimitive? = this["v"] as? JsonPrimitive

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

    private fun JsonObject?.orEmpty(): Map<String, JsonElement> = this ?: emptyMap()

    /** An hour of the day drawn from [weights] (listening time per hour) at [fraction] in [0, 1). */
    private fun hourFor(weights: List<Double>, fraction: Double): Int {
        val total = weights.sum()
        if (weights.size != 24 || total <= 0.0) return (fraction * 24).toInt().coerceIn(0, 23)
        var acc = 0.0
        weights.forEachIndexed { hour, w ->
            acc += w / total
            if (fraction < acc) return hour
        }
        return 23
    }

    /** A fraction in [0, 1) fixed by [key], so importing the same backup twice adds nothing new. */
    private fun stableFraction(key: String): Double {
        var hash = -0x340d631b7bdddcdbL
        key.encodeToByteArray().forEach { byte -> hash = (hash xor (byte.toLong() and 0xff)) * 0x100000001b3L }
        return (hash ushr 11).toDouble() / (1L shl 53).toDouble()
    }

    private fun durationSeconds(text: String): Int? {
        val parts = text.split(':').map { it.toIntOrNull() ?: return null }
        return parts.fold(0) { acc, p -> acc * 60 + p }.takeIf { it > 0 }
    }
}

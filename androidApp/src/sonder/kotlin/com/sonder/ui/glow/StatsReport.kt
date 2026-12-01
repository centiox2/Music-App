package com.sonder.ui.glow

import com.metrolist.shared.db.HistoryBucket
import com.metrolist.shared.db.HistoryStatisticsSnapshot
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.isPlayable
import com.metrolist.shared.db.mobileHistoryStatisticsSnapshot
import com.sonder.backend.model.Song
import com.sonder.backend.toSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The periods the Statistics page offers. */
enum class StatsPeriod(val label: String, val days: Long?) {
    WEEK("7 days", 7),
    MONTH("30 days", 30),
    HALF_YEAR("6 months", 182),
    LIFETIME("Lifetime", null),
    ;

    /** The first day this period covers, or null for all of it. */
    fun start(today: LocalDate): LocalDate? = days?.let { today.minusDays(it - 1) }
}

/** A ranked album or artist. */
data class RankedEntry(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val browseId: String?,
    val plays: Int,
    val ms: Long,
)

data class RankedSong(val song: Song, val plays: Int, val ms: Long)

/** Everything the Statistics page draws, for one period. */
data class StatsReport(
    val period: StatsPeriod,
    val totalMs: Long,
    val plays: Int,
    val albums: Int,
    val artists: Int,
    val songs: List<RankedSong>,
    val topAlbums: List<RankedEntry>,
    val topArtists: List<RankedEntry>,
    /** Plays per day over the last weeks, for the activity grid whatever the period. */
    val dailyPlays: Map<LocalDate, Int>,
    val hourPlays: List<Int>,
    val busiestWeekday: DayOfWeek?,
    val longestStreak: Int,
    val perDayMs: Long,
) {
    val isEmpty: Boolean get() = plays == 0
}

/** Days of history the activity grid covers. */
const val ACTIVITY_DAYS = 11L * 7

/**
 * Builds a [StatsReport] for [period] from Metrolist's listening history, the plays its player
 * records on this phone (and any history imported into it).
 */
suspend fun MusicDatabase.statsReport(period: StatsPeriod, today: LocalDate = LocalDate.now()): StatsReport =
    withContext(Dispatchers.Default) {
        val zone = ZoneId.systemDefault()
        val until = System.currentTimeMillis()
        val since = period.start(today)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L
        val activitySince = today.minusDays(ACTIVITY_DAYS + 7).atStartOfDay(zone).toInstant().toEpochMilli()
        coroutineScope {
            val main = async { mobileHistoryStatisticsSnapshot(since, until) }
            val activity = if (since <= activitySince) null else async { mobileHistoryStatisticsSnapshot(activitySince, until) }
            build(period, today, main.await(), activity?.await())
        }
    }

private fun build(period: StatsPeriod, today: LocalDate, s: HistoryStatisticsSnapshot, activity: HistoryStatisticsSnapshot?): StatsReport {
    val songsById = s.songItems.associateBy { it.id }
    val songs = s.songs.filter { it.isPlayable }.mapNotNull { group ->
        songsById[group.songId]?.let { RankedSong(it.toSong(), group.playCount, group.playTimeMs) }
    }
    val periodDays = s.daily.dailyCounts()
    val dailyPlays = (activity ?: s).daily.dailyCounts()
    val hours = IntArray(24)
    s.hourly.forEach { b -> b.bucket.toIntOrNull()?.takeIf { it in 0..23 }?.let { hours[it] += b.playCount } }

    val busiest = periodDays.entries.groupBy({ it.key.dayOfWeek }, { it.value })
        .mapValues { it.value.sum() }.maxByOrNull { it.value }?.key
    var longest = 0
    var run = 0
    var previous: LocalDate? = null
    for (day in periodDays.keys.sorted()) {
        run = if (previous != null && previous.plusDays(1) == day) run + 1 else 1
        longest = maxOf(longest, run)
        previous = day
    }
    val spanDays = period.days ?: periodDays.keys.minOrNull()?.let { ChronoUnit.DAYS.between(it, today) + 1 } ?: 0L
    val total = s.totals.playTimeMs
    return StatsReport(
        period = period,
        totalMs = total,
        plays = s.totals.playCount,
        albums = s.albums.size,
        artists = s.artists.size,
        songs = songs,
        topAlbums = s.albums.map { RankedEntry(it.name, it.artists, it.thumbnailUrl, it.id, it.playCount, it.playTimeMs) },
        topArtists = s.artists.map { RankedEntry(it.name, null, it.thumbnailUrl, it.id, it.playCount, it.playTimeMs) },
        dailyPlays = dailyPlays,
        hourPlays = hours.toList(),
        busiestWeekday = busiest,
        longestStreak = longest,
        perDayMs = if (spanDays > 0) total / spanDays else 0L,
    )
}

private fun List<HistoryBucket>.dailyCounts(): Map<LocalDate, Int> =
    mapNotNull { b -> runCatching { LocalDate.parse(b.bucket) }.getOrNull()?.let { it to b.playCount } }
        .filter { it.second > 0 }
        .toMap()

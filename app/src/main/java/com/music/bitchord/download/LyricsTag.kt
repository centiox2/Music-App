package com.music.bitchord.download

import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The lyrics to write into a track [Downloads] is about to save, as LRC text.
 *
 * The same lookup the player does — [LyricsRepository], the same four
 * databases, the same user's pick of which of them may be asked — turned into
 * the one string [MediaTagger] can hand a container. A download is the moment
 * to do it: the lyrics are fetched over the connection that was already good
 * enough to pull the audio down, and they land in the file rather than in a
 * cache, so they survive the app being cleared and travel with the track if it
 * is copied off the device.
 *
 * Gated on [AppSettings.syncedLyrics] and [AppSettings.lyricsSources] rather
 * than on a switch of its own. Those settings are not about the player screen,
 * they are about whether this app may contact third-party lyric services at
 * all and which ones — and a download quietly asking a source the user
 * unticked would be the same request they said no to, made somewhere they
 * weren't looking.
 *
 * Never throws for anything but cancellation. A download that has otherwise
 * succeeded must not be undone by a lyrics server being down, which is the same
 * bargain [MediaTagger] makes for cover art.
 */
internal object LyricsTag {

    private const val TAG = "BitChord"

    /**
     * An LRC document for [track], or null when there is nothing worth writing.
     *
     * Null covers four different things on purpose, because the caller does the
     * same thing for all of them: the feature is off, the track has no lyrics
     * published, the lookup failed, or the answer was unusable.
     */
    /**
     * The two forms of one track's lyrics.
     *
     * [plain] is what goes in the container's own lyrics field, where every
     * other player looks. [enhanced] is the same lines with their word timings
     * kept, in a field only this app reads — null when the source was
     * line-synced and there was nothing extra to say. See
     * [toEnhancedLrc][com.music.bitchord.data.lyrics.toEnhancedLrc] for why
     * they are two fields rather than one.
     */
    internal class Embeddable(val plain: String, val enhanced: String?)

    suspend fun forTrack(track: Song): Embeddable? {
        // Album and playlist rows do not always carry a duration; the title, artist and album
        // still give the sources a match, and zero means unknown to them.
        val durationMs = track.durationMillis()
        val query = com.music.bitchord.data.LyricsQuery.of(track.title, track.artist, track.isVideo)
        // Metrolist's lookup, the same one the player uses (and so its saved copy when the song
        // was played first).
        val found = try {
            withTimeoutOrNull(LOOKUP_MS) {
                com.metrolist.shared.repository.SonderLyricsRepository.getLyrics(
                    videoId = track.videoId,
                    title = query.title,
                    artist = query.artist,
                    duration = durationMs.takeIf { it > 0 },
                    album = track.albumName,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "no lyrics for ${track.videoId}: ${e.message}")
            return null
        } ?: return null
        val entries = com.metrolist.shared.repository.SonderLyricsRepository.entriesOf(found.lyrics) ?: return null

        // The standard field gets plain line-timed LRC, what every other player reads.
        val lrc = com.metrolist.shared.repository.SonderLyricsRepository.plainLrc(entries)
        if (lrc.isBlank() || lrc.length > MAX_LRC_CHARS) {
            // A cap on a malformed or hostile response, not a judgement about songs.
            if (lrc.isNotBlank()) Log.w(TAG, "lyrics for ${track.videoId} are ${lrc.length} chars; not embedding")
            return null
        }
        // Sonder's own field keeps the source's text as Metrolist reads it (word timing, duet
        // voices, background vocals), when it has more than line timing to offer.
        val wordSynced = entries.any { e -> e.words.orEmpty().any { !it.isLineTimed } }
        val enhanced = found.lyrics.takeIf { wordSynced && it.isNotBlank() && it.length <= MAX_LRC_CHARS * 2 }
        Log.d(TAG, "embedding ${found.provider} lyrics for ${track.videoId}" + if (enhanced != null) " (word-synced)" else "")
        return Embeddable(plain = lrc, enhanced = enhanced)
    }

    /**
     * The most LRC one track may contribute to its own file.
     *
     * A long song's stamped sheet runs to a few thousand characters, so this is
     * an order of magnitude clear of anything genuine — it is a ceiling on a
     * malformed or hostile response, not a judgement about songs.
     */
    private const val MAX_LRC_CHARS = 64_000

    /**
     * How long the lookup may hold a finished download up.
     *
     * Usually nothing: [Downloads] starts this before the transfer, so by the
     * time there are bytes to tag the answer has normally been waiting a while.
     * This is the ceiling for the case where it hasn't — a short track on a fast
     * connection, or a service that has stopped answering — and it is finite
     * because the alternative is a saved file the user can see in the queue,
     * complete, held back on a lyric server.
     *
     * Note that it bounds the *wait*, not the request. Cancelling a download
     * mid-lookup cannot interrupt a blocking socket read, so the queue still
     * waits out whichever HTTP call is in flight (its own timeouts, not this
     * one) before it moves on. The same is true of the lossless search this
     * sits beside — see `Downloads.SOURCE_LOOKUP_MS`.
     *
     * Widened from fifteen seconds, which was sized on the assumption in the
     * paragraph above — that the transfer has usually been paying for this
     * already by the time anyone waits on it. On a bulk download that
     * assumption doesn't hold twice over: four workers are racing four lyric
     * providers apiece over one connection, and a lossless transfer that lands
     * in a few seconds gives the lookup almost none of the head start it was
     * budgeted. Tracks were finishing with the lookup still outstanding, which
     * from outside is a queue that saved lyrics for some songs and not others.
     * Whatever this costs is paid once; the file is kept.
     */
    private const val LOOKUP_MS = 30_000L
}

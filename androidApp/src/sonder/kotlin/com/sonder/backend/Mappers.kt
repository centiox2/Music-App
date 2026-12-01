package com.sonder.backend

import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.AlbumTiny
import com.metrolist.shared.model.BrowseItem as MetroBrowseItem
import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.EpisodeItem
import com.metrolist.shared.model.HomeSection
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.PodcastItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.sonder.backend.model.ArtistRef
import com.sonder.backend.model.BrowseItem
import com.sonder.backend.model.BrowseType
import com.sonder.backend.model.HomeShelf
import com.sonder.backend.model.SearchResult
import com.sonder.backend.model.ShelfItem
import com.sonder.backend.model.ShelfLayout
import com.sonder.backend.model.Song
import com.sonder.backend.model.UserPlaylist
import com.sonder.backend.model.shelfLayoutFor
import java.util.concurrent.ConcurrentHashMap

/**
 * The Cover Glow screens speak BitChord's flat [Song]; Metrolist speaks
 * [SongItem], which carries more (endpoint params, library tokens, upload ids)
 * than a [Song] can hold. Every [SongItem] that crosses into the UI is kept
 * here by video id, so a [Song] handed back for playback or a menu action
 * turns into the very item Metrolist produced, not a lossy rebuild.
 */
object SongItems {
    private val byId = ConcurrentHashMap<String, SongItem>()

    fun remember(item: SongItem) {
        byId[item.id] = item
    }

    operator fun get(videoId: String): SongItem? = byId[videoId]
}

fun SongItem.toSong(): Song {
    SongItems.remember(this)
    val credits = (canonicalArtists ?: artists).map { ArtistRef(it.name, it.id) }
    return Song(
        videoId = id,
        title = customTitle ?: canonicalTitle ?: title,
        artist = customArtist ?: credits.joinToString(", ") { it.name },
        thumbnailUrl = thumbnail,
        durationText = duration?.takeIf { it > 0 }?.let(::durationText),
        artistId = credits.firstOrNull()?.browseId,
        artists = credits,
        albumId = album?.id,
        albumName = album?.name,
        isVideo = isVideoType(musicVideoType),
        setVideoId = playlistSetVideoId,
        trackNumber = trackNumber,
        isExplicit = isExplicit,
    )
}

fun Song.toSongItem(): SongItem =
    SongItems[videoId] ?: SongItem(
        id = videoId,
        title = title,
        thumbnail = thumbnailUrl,
        artists = artists.map { ArtistTiny(it.browseId, it.name) }
            .ifEmpty { listOf(ArtistTiny(artistId, artist)) },
        album = albumId?.let { AlbumTiny(it, albumName.orEmpty()) },
        duration = durationText?.let(::parseDuration),
        isExplicit = isExplicit == true,
        playlistSetVideoId = setVideoId,
        trackNumber = trackNumber,
    )

fun List<Song>.toSongItems(): List<SongItem> = map { it.toSongItem() }

fun List<SongItem>.toSongs(): List<Song> = map { it.toSong() }

/** OMV and UGC videos draw as 16:9; ATV (catalogue audio) and unknowns as squares. */
private fun isVideoType(type: String?): Boolean =
    type == "MUSIC_VIDEO_TYPE_OMV" || type == "MUSIC_VIDEO_TYPE_UGC" || type == "MUSIC_VIDEO_TYPE_UNSPECIFIED_VIDEO" ||
        type == "MUSIC_VIDEO_TYPE_VIDEO"

private fun durationText(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun parseDuration(text: String): Long? {
    val parts = text.trim().split(":").map { it.toLongOrNull() ?: return null }
    return parts.fold(0L) { acc, n -> acc * 60 + n }
}

private fun List<ArtistTiny>.names(): String = joinToString(", ") { it.name }

/** Where a non-song item opens, as the old BitChord browse ids did. */
fun YTItem.browseType(): BrowseType = when (this) {
    is AlbumItem -> BrowseType.ALBUM
    is ArtistItem -> BrowseType.ARTIST
    is PlaylistItem -> BrowseType.PLAYLIST
    else -> BrowseType.OTHER
}

/** Metrolist keeps playlists by bare id; pages are browsed with the `VL` prefix. */
fun playlistBrowseId(id: String): String = if (id.startsWith("VL") || id.startsWith("RD")) id else "VL$id"

fun YTItem.browseId(): String? = when (this) {
    is AlbumItem -> id
    is ArtistItem -> channelId ?: id
    is PlaylistItem -> playlistBrowseId(id)
    is PodcastItem -> id
    is MetroBrowseItem -> id
    else -> null
}

/** The line under an item, with the Glow screens' "·" between parts rather than YouTube's "•". */
fun YTItem.subtitle(): String = rawSubtitle().replace(BULLET, " · ")

private val BULLET = Regex("""\s*•\s*""")

private fun YTItem.rawSubtitle(): String = when (this) {
    is SongItem -> listOfNotNull(artists.names().ifBlank { null }, album?.name).joinToString(" • ")
    is AlbumItem -> listOfNotNull(type, artists.names().ifBlank { null }, year).joinToString(" • ")
    is ArtistItem -> subscribers ?: monthlyListeners ?: "Artist"
    is PlaylistItem -> subtitle ?: listOfNotNull(author, songCount).joinToString(" • ")
    is PodcastItem -> author.orEmpty()
    is EpisodeItem -> listOfNotNull(author?.name, publishDateText).joinToString(" • ")
    is MetroBrowseItem -> subtitle.orEmpty()
}

fun YTItem.toShelfItem(): ShelfItem = when (this) {
    is SongItem -> {
        SongItems.remember(this)
        ShelfItem(title, subtitle(), thumbnail, videoId = id, browseId = null, isVideo = isVideoType(musicVideoType))
    }
    is EpisodeItem -> ShelfItem(title, subtitle(), thumbnail, videoId = id, browseId = null)
    else -> ShelfItem(title, subtitle(), thumbnail, videoId = null, browseId = browseId())
}

fun YTItem.toBrowseItem(): BrowseItem? = browseId()?.let { BrowseItem(it, title, subtitle(), thumbnail, browseType()) }

fun YTItem.toSearchResult(top: Boolean = false): SearchResult? = when (this) {
    is SongItem -> if (top) SearchResult.TopTrack(toSong()) else SearchResult.Track(toSong())
    else -> toBrowseItem()?.let { SearchResult.Browse(it) }
}

fun HomeSection.toShelf(): HomeShelf? {
    val shelfItems = items.map { it.toShelfItem() }
    if (shelfItems.isEmpty()) return null
    return HomeShelf(
        title = title,
        items = shelfItems,
        subtitle = subtitle.orEmpty(),
        moreBrowseId = browseId,
        moreParams = params,
        layout = if (isListStyle) ShelfLayout.LIST else shelfLayoutFor(title, shelfItems, fromList = false),
    )
}

fun shelfOf(title: String, items: List<YTItem>, layout: ShelfLayout? = null): HomeShelf? {
    if (items.isEmpty()) return null
    val shelfItems = items.map { it.toShelfItem() }
    return HomeShelf(title, shelfItems, layout = layout ?: shelfLayoutFor(title, shelfItems, fromList = false))
}

fun com.metrolist.shared.model.UserPlaylist.toUserPlaylist(): UserPlaylist =
    UserPlaylist(
        playlistId = id.removePrefix("VL"),
        title = name,
        subtitle = listOfNotNull(author, songCount?.let { "$it songs" }).joinToString(" • "),
        thumbnailUrl = thumbnailUrl,
    )

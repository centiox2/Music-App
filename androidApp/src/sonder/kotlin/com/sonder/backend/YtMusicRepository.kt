package com.sonder.backend

import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.SongLikeState
import com.sonder.backend.model.SearchFilter
import com.sonder.backend.model.SearchResult
import com.sonder.backend.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The handful of one-off YouTube Music lookups the Cover Glow screens make
 * outside the view model, answered by Metrolist's repository.
 */
object YtMusicRepository {
    /** YouTube Music's Liked Music playlist, as a page id. */
    const val LIKED_MUSIC = "VLLM"

    /** The library shelf that lists the account's playlists. */
    const val PLAYLISTS_SHELF = "Playlists"

    private val yt get() = GlobalYouTube.repository

    /** Every song of a playlist or album, all pages. Liked Music comes from Metrolist's like state. */
    suspend fun allSongs(browseId: String): Result<List<Song>> = withContext(Dispatchers.IO) {
        runCatching {
            when {
                browseId == LIKED_MUSIC || browseId == "LM" -> SongLikeState.likedSongsFlow.value.toSongs()
                browseId.startsWith("MPRE") -> yt.getAlbum(browseId)?.songs.orEmpty().toSongs()
                else -> {
                    var page = yt.getPlaylistPageData(browseId.removePrefix("VL"))
                    while (page.hasMore && page.songs.size < 5000) page = yt.continuePlaylistPage(page)
                    page.songs.toSongs()
                }
            }
        }
    }

    /** An artist's channel id from their name, for credits that came without one. */
    suspend fun findArtistPageId(name: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            yt.searchFiltered(name, com.metrolist.shared.model.SearchFilter.ARTIST).items
                .filterIsInstance<ArtistItem>()
                .firstOrNull { it.title.equals(name, ignoreCase = true) }
                ?.let { it.channelId ?: it.id }
        }
    }

    /** A track with its artist and album links filled in, from its video id. */
    suspend fun trackLinks(videoId: String): Result<Song?> = withContext(Dispatchers.IO) {
        runCatching { yt.getSongMetadata(videoId)?.toSong() }
    }

    suspend fun search(query: String, filter: SearchFilter): Result<List<SearchResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val metro = when (filter) {
                SearchFilter.ALBUMS -> com.metrolist.shared.model.SearchFilter.ALBUM
                SearchFilter.ARTISTS -> com.metrolist.shared.model.SearchFilter.ARTIST
                SearchFilter.PLAYLISTS -> com.metrolist.shared.model.SearchFilter.FEATURED_PLAYLIST
                SearchFilter.VIDEOS -> com.metrolist.shared.model.SearchFilter.VIDEO
                else -> com.metrolist.shared.model.SearchFilter.SONG
            }
            yt.searchFiltered(query, metro).items.mapNotNull { it.toSearchResult() }
        }
    }
}

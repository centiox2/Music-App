package com.sonder.backend

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.shared.api.YouTubeRepository
import com.metrolist.shared.api.lyrics.LyricsUtils
import com.metrolist.shared.auth.AuthManager
import com.metrolist.shared.model.AlbumItem
import com.metrolist.shared.model.ArtistItem
import com.metrolist.shared.model.LyricsProvider
import com.metrolist.shared.model.LyricsProviderResult
import com.metrolist.shared.model.PlaylistItem
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.YTItem
import com.metrolist.shared.repository.LyricsRepository
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.SongLikeState
import com.sonder.backend.lyrics.LyricAlignment
import com.sonder.backend.lyrics.LyricLine
import com.sonder.backend.lyrics.LyricWord
import com.sonder.backend.lyrics.LyricsProviderState
import com.sonder.backend.lyrics.LyricsSource
import com.sonder.backend.model.Account
import com.sonder.backend.model.BrowseType
import com.sonder.backend.model.DetailPage
import com.sonder.backend.model.EntityType
import com.sonder.backend.model.HomeShelf
import com.sonder.backend.model.LibraryPage
import com.sonder.backend.model.LibraryState
import com.sonder.backend.model.LikeStatus
import com.sonder.backend.model.MoodGenre
import com.sonder.backend.model.MoodGenreSection
import com.sonder.backend.model.PlaylistPrivacy
import com.sonder.backend.model.SearchFilter
import com.sonder.backend.model.SearchHistoryEntity
import com.sonder.backend.model.SearchResult
import com.sonder.backend.model.ShelfLayout
import com.sonder.backend.model.Song
import com.sonder.backend.model.SubscriptionState
import com.sonder.backend.model.UiState
import com.sonder.backend.model.UserPlaylist
import com.metrolist.shared.api.PlaylistPage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koin.mp.KoinPlatform

/**
 * The data layer the Cover Glow screens were written against — BitChord's
 * view model, member for member — carried out by Metrolist: its YouTube Music
 * repository, like state, lyrics repository and settings. The screens keep
 * calling what they always called; everything behind it is Metrolist's.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    enum class Feed { HOME, EXPLORE, LIBRARY }

    private val yt: YouTubeRepository get() = GlobalYouTube.repository
    private val lyricsRepo: LyricsRepository? get() = KoinPlatform.getKoinOrNull()?.getOrNull()
    private val auth = AuthManager()
    private val prefs = application.getSharedPreferences("sonder", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    // ---- Account -------------------------------------------------------------------------

    private val _signedIn = MutableStateFlow(auth.isLoggedIn)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private val _account = MutableStateFlow(currentAccount())
    val account: StateFlow<Account?> = _account.asStateFlow()

    private fun currentAccount(): Account? =
        if (!auth.isLoggedIn) null else Account(auth.accountName, auth.accountEmail, auth.accountThumbnail.ifBlank { null })

    /** Re-reads the session after Metrolist's sign-in screen stores one. */
    fun refreshAccount() {
        _signedIn.value = auth.isLoggedIn
        _account.value = currentAccount()
        if (auth.isLoggedIn) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { auth.fetchAndSaveAccountInfo() }
                _account.value = currentAccount()
                SongLikeState.refreshLikesFromRemoteAsync()
            }
        }
        loadHome()
        loadPlaylists()
    }

    fun signOut() {
        viewModelScope.launch {
            auth.clearAllCredentials()
            refreshAccount()
            _library.value = UiState.Loading
            _playlists.value = emptyList()
        }
    }

    // ---- Likes ---------------------------------------------------------------------------

    val likeStatuses: StateFlow<Map<String, LikeStatus>> =
        SongLikeState.likedSongsFlow
            .map { liked -> liked.associate { it.id to LikeStatus.LIKE } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun toggleLike(videoId: String) {
        val item = SongItems[videoId] ?: return
        SongLikeState.toggleLike(item)
    }

    /** Returns the status before the change, as BitChord did, so the caller knows whether to skip. */
    fun toggleDislike(videoId: String): LikeStatus? {
        val item = SongItems[videoId] ?: return null
        val before = when {
            SongLikeState.isLiked(videoId) -> LikeStatus.LIKE
            SongLikeState.isDisliked(videoId) -> LikeStatus.DISLIKE
            else -> LikeStatus.INDIFFERENT
        }
        SongLikeState.toggleDislike(item)
        return before
    }

    fun loadSongMenu(videoId: String?) = Unit

    // ---- Home ----------------------------------------------------------------------------

    private val _home = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val home: StateFlow<UiState<List<HomeShelf>>> = _home.asStateFlow()
    private var homeContinuation: String? = null
    private var homeJob: Job? = null

    private val _refreshing = MutableStateFlow<Set<Feed>>(emptySet())
    val refreshing: StateFlow<Set<Feed>> = _refreshing.asStateFlow()

    fun loadHome() {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            if (_home.value !is UiState.Success) _home.value = UiState.Loading
            val result = runCatching { onIo { yt.getHomePageData() } }
            result.onSuccess { page ->
                homeContinuation = page.continuation
                _home.value = UiState.Success(page.sections.mapNotNull { it.toShelf() })
            }.onFailure {
                // Cancelled because the session changed: the session watcher loads Home again.
                if (it is CancellationException) return@launch
                if (_home.value !is UiState.Success) _home.value = UiState.Error(it.message ?: "Couldn't load Home")
            }
        }
    }

    fun loadMoreHome() {
        val token = homeContinuation ?: return
        homeContinuation = null
        viewModelScope.launch {
            val (sections, next) = runCatching {
                withContext(Dispatchers.IO) { yt.getHomeSectionsContinuation(token, loadAllPages = false) }
            }.getOrNull() ?: return@launch
            homeContinuation = next
            val current = (_home.value as? UiState.Success)?.data.orEmpty()
            _home.value = UiState.Success(current + sections.mapNotNull { it.toShelf() })
        }
    }

    fun refresh(feed: Feed) {
        _refreshing.update { it + feed }
        val job = when (feed) {
            Feed.HOME -> { loadHome(); homeJob }
            Feed.EXPLORE -> { loadExplore(); null }
            Feed.LIBRARY -> { loadLibrary(); libraryJob }
        }
        viewModelScope.launch {
            job?.join()
            _refreshing.update { it - feed }
        }
    }

    // ---- Explore, moods & genres ---------------------------------------------------------

    private val _explore = MutableStateFlow<UiState<List<MoodGenreSection>>>(UiState.Loading)
    val explore: StateFlow<UiState<List<MoodGenreSection>>> = _explore.asStateFlow()

    private val _selectedMoodGenre = MutableStateFlow<MoodGenre?>(null)
    val selectedMoodGenre: StateFlow<MoodGenre?> = _selectedMoodGenre.asStateFlow()

    private val _moodGenreShelves = MutableStateFlow<UiState<List<HomeShelf>>>(UiState.Loading)
    val moodGenreShelves: StateFlow<UiState<List<HomeShelf>>> = _moodGenreShelves.asStateFlow()

    fun loadExplore() {
        viewModelScope.launch {
            if (_explore.value !is UiState.Success) _explore.value = UiState.Loading
            runCatching { onIo { yt.getBrowsePageData("FEmusic_moods_and_genres") } }
                .onSuccess { page ->
                    _explore.value = UiState.Success(
                        page.sections.mapNotNull { section ->
                            val moods = section.items.mapNotNull { item ->
                                (item as? com.metrolist.shared.model.BrowseItem)?.let {
                                    MoodGenre(it.title, it.id, it.params, it.thumbnail)
                                }
                            }
                            moods.takeIf { it.isNotEmpty() }?.let { MoodGenreSection(section.title, it) }
                        },
                    )
                }
                .onFailure { if (it is CancellationException) return@onFailure; _explore.value = UiState.Error(it.message ?: "Couldn't load Explore") }
        }
    }

    fun openMoodGenre(item: MoodGenre) {
        _selectedMoodGenre.value = item
        _moodGenreShelves.value = UiState.Loading
        viewModelScope.launch {
            runCatching { onIo { yt.getBrowsePageData(item.browseId, item.params, item.title) } }
                .onSuccess { page -> _moodGenreShelves.value = UiState.Success(page.sections.mapNotNull { it.toShelf() }) }
                .onFailure { if (it is CancellationException) return@onFailure; _moodGenreShelves.value = UiState.Error(it.message ?: "Couldn't load ${item.title}") }
        }
    }

    fun closeMoodGenre(): Boolean {
        if (_selectedMoodGenre.value == null) return false
        _selectedMoodGenre.value = null
        return true
    }

    // ---- Search --------------------------------------------------------------------------

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results: StateFlow<UiState<List<SearchResult>>?> = _results.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _typeahead = MutableStateFlow<List<SearchResult>>(emptyList())
    val typeaheadResults: StateFlow<List<SearchResult>> = _typeahead.asStateFlow()

    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    private val _searchScrollReset = MutableStateFlow(0)
    val searchScrollReset: StateFlow<Int> = _searchScrollReset.asStateFlow()

    private var searchContinuation: String? = null
    private var searchJob: Job? = null
    private var suggestJob: Job? = null

    fun onQueryChange(newValue: String) {
        _query.value = newValue
        suggestJob?.cancel()
        if (newValue.isBlank()) {
            _suggestions.value = emptyList()
            _typeahead.value = emptyList()
            _results.value = null
            return
        }
        suggestJob = viewModelScope.launch {
            kotlinx.coroutines.delay(150)
            val s = runCatching { onIo { yt.getSearchSuggestions(newValue) } }.getOrNull()
            _suggestions.value = s?.queries.orEmpty()
            _typeahead.value = s?.recommendedItems.orEmpty().mapNotNull { it.toSearchResult() }
        }
    }

    fun onFilterChange(value: SearchFilter) {
        _filter.value = value
        if (_query.value.isNotBlank()) submitSearch()
    }

    fun searchFor(term: String) {
        _query.value = term
        submitSearch()
    }

    fun submitSearch() {
        val q = _query.value.trim()
        if (q.isEmpty()) return
        rememberQuery(q)
        searchJob?.cancel()
        _results.value = UiState.Loading
        _searchScrollReset.update { it + 1 }
        searchContinuation = null
        searchJob = viewModelScope.launch {
            val filter = _filter.value
            runCatching {
                withContext(Dispatchers.IO) {
                    when (val metro = filter.toMetrolist()) {
                        null -> yt.getSearchSummary(q, recordSearchHistory = !Settings.shared.pauseSearchHistory)
                            .summaries.flatMap { summary ->
                                summary.items.mapIndexedNotNull { i, item -> item.toSearchResult(top = summary.isTopResult && i == 0) }
                            }
                        else -> yt.searchFiltered(q, metro).also { searchContinuation = it.continuation }
                            .items.mapNotNull { it.toSearchResult() }
                    }
                }
            }.onSuccess { _results.value = UiState.Success(it) }
                .onFailure { if (it is CancellationException) return@onFailure; _results.value = UiState.Error(it.message ?: "Search failed") }
        }
    }

    fun loadMoreSearchResults() {
        val token = searchContinuation ?: return
        val metro = _filter.value.toMetrolist() ?: return
        val current = (_results.value as? UiState.Success)?.data ?: return
        searchContinuation = null
        _searchLoadingMore.value = true
        viewModelScope.launch {
            runCatching { onIo { yt.searchFiltered(_query.value, metro, token) } }
                .onSuccess { page ->
                    searchContinuation = page.continuation
                    _results.value = UiState.Success(current + page.items.mapNotNull { it.toSearchResult() })
                }
            _searchLoadingMore.value = false
        }
    }

    private fun SearchFilter.toMetrolist(): com.metrolist.shared.model.SearchFilter? = when (this) {
        SearchFilter.ALL -> null
        SearchFilter.SONGS -> com.metrolist.shared.model.SearchFilter.SONG
        SearchFilter.VIDEOS -> com.metrolist.shared.model.SearchFilter.VIDEO
        SearchFilter.ALBUMS -> com.metrolist.shared.model.SearchFilter.ALBUM
        SearchFilter.ARTISTS -> com.metrolist.shared.model.SearchFilter.ARTIST
        SearchFilter.PLAYLISTS -> com.metrolist.shared.model.SearchFilter.FEATURED_PLAYLIST
    }

    // Recent searches: queries and opened results, newest first, on this device.
    private val historySerializer = ListSerializer(SearchHistoryEntity.serializer())
    private val _searchHistory = MutableStateFlow(readSearchHistory())
    val searchHistory: StateFlow<List<SearchHistoryEntity>> = _searchHistory.asStateFlow()

    private fun readSearchHistory(): List<SearchHistoryEntity> =
        prefs.getString("search_history", null)?.let { runCatching { json.decodeFromString(historySerializer, it) }.getOrNull() }.orEmpty()

    private fun writeSearchHistory(list: List<SearchHistoryEntity>) {
        _searchHistory.value = list.take(50)
        prefs.edit().putString("search_history", json.encodeToString(historySerializer, _searchHistory.value)).apply()
    }

    private fun rememberQuery(q: String) {
        if (Settings.shared.pauseSearchHistory) return
        recordEntity(SearchHistoryEntity("q:$q", q, "", null, EntityType.OTHER))
    }

    fun recordEntity(entity: SearchHistoryEntity) {
        if (Settings.shared.pauseSearchHistory) return
        writeSearchHistory(listOf(entity) + _searchHistory.value.filterNot { it.id == entity.id })
    }

    fun removeSearch(id: String) = writeSearchHistory(_searchHistory.value.filterNot { it.id == id })

    fun clearSearchHistory() = writeSearchHistory(emptyList())

    // ---- Library -------------------------------------------------------------------------

    private val _library = MutableStateFlow<UiState<LibraryPage>>(UiState.Loading)
    val library: StateFlow<UiState<LibraryPage>> = _library.asStateFlow()
    private var libraryJob: Job? = null

    fun ensureLibrary() {
        if (_library.value !is UiState.Success) loadLibrary()
    }

    fun onLibraryShown() = ensureLibrary()

    private var libraryRequested = false

    fun loadLibrary() {
        libraryRequested = true
        if (!auth.isLoggedIn) {
            _library.value = UiState.Success(LibraryPage(likedSongs(), emptyList(), emptyList()))
            return
        }
        libraryJob?.cancel()
        libraryJob = viewModelScope.launch {
            if (_library.value !is UiState.Success) _library.value = UiState.Loading
            runCatching { onIo { yt.getCompleteLibraryItemsResult(force = false) } }
                .onSuccess { result ->
                    val items = result.items
                    val shelves = listOfNotNull(
                        shelfOf("Playlists", items.filterIsInstance<PlaylistItem>(), ShelfLayout.CARDS),
                        shelfOf("Albums", items.filterIsInstance<AlbumItem>(), ShelfLayout.CARDS),
                        shelfOf("Artists", items.filterIsInstance<ArtistItem>(), ShelfLayout.CARDS),
                    )
                    _library.value = UiState.Success(
                        LibraryPage(
                            likedSongs = likedSongs(),
                            librarySongs = items.filterIsInstance<SongItem>().toSongs(),
                            shelves = shelves,
                        ),
                    )
                }
                .onFailure { if (it is CancellationException) return@onFailure; if (_library.value !is UiState.Success) _library.value = UiState.Error(it.message ?: "Couldn't load your library") }
        }
    }

    private fun likedSongs(): List<Song> = SongLikeState.likedSongsFlow.value.toSongs()

    private val _history = MutableStateFlow<UiState<List<Song>>>(UiState.Loading)
    val history: StateFlow<UiState<List<Song>>> = _history.asStateFlow()

    fun loadHistory() {
        viewModelScope.launch {
            if (!auth.isLoggedIn) {
                _history.value = UiState.Success(emptyList())
                return@launch
            }
            runCatching { onIo { yt.getHistoryResult() } }
                .onSuccess { r -> _history.value = UiState.Success(r.entries.map { it.song.toSong() }) }
                .onFailure { if (it is CancellationException) return@onFailure; _history.value = UiState.Error(it.message ?: "Couldn't load history") }
        }
    }

    // ---- Playlists -----------------------------------------------------------------------

    private val _playlists = MutableStateFlow<List<UserPlaylist>>(emptyList())
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    private val _playlistsLoading = MutableStateFlow(false)
    val playlistsLoading: StateFlow<Boolean> = _playlistsLoading.asStateFlow()

    private val _playlistOwned = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val playlistOwned: StateFlow<Map<String, Boolean>> = _playlistOwned.asStateFlow()

    fun loadPlaylists() {
        if (!auth.isLoggedIn) return
        _playlistsLoading.value = true
        viewModelScope.launch {
            runCatching { onIo { yt.getUserPlaylistsResult() } }
                .onSuccess { r ->
                    val owned = r.items.filterIsInstance<PlaylistItem>().filter { it.isEditable }
                    _playlists.value = owned.map { UserPlaylist(it.id.removePrefix("VL"), it.title, it.subtitle ?: it.author.orEmpty(), it.thumbnail) }
                    _playlistOwned.update { map -> map + owned.associate { playlistBrowseId(it.id) to true } }
                }
            _playlistsLoading.value = false
        }
    }

    fun editablePlaylist(browseId: String?): UserPlaylist? {
        val id = browseId?.removePrefix("VL") ?: return null
        return _playlists.value.firstOrNull { it.playlistId == id }
    }

    fun resolvePlaylistOwnership(browseId: String?) {
        if (browseId == null || browseId in _playlistOwned.value) return
        if (_playlists.value.isEmpty()) loadPlaylists()
    }

    fun createPlaylistWithVideoIds(
        title: String,
        privacy: PlaylistPrivacy,
        videoIds: List<String>,
        songs: List<Song> = emptyList(),
        onResult: ((browseId: String?, title: String, savedLocally: Boolean) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            val id = withContext(Dispatchers.IO) {
                yt.createPlaylist(title).getOrNull()?.also { playlistId ->
                    videoIds.forEach { yt.addToPlaylist(playlistId, it, notifyChange = false) }
                }
            }
            if (id != null) loadPlaylists()
            onResult?.invoke(id?.let(::playlistBrowseId), title, false)
        }
    }

    fun addToPlaylists(
        playlists: List<UserPlaylist>,
        song: Song,
        onResult: (added: Int, alreadyThere: Int, failed: Int) -> Unit = { _, _, _ -> },
    ) {
        viewModelScope.launch {
            var added = 0
            var already = 0
            var failed = 0
            withContext(Dispatchers.IO) {
                playlists.forEach { p ->
                    val r = yt.addToPlaylist(p.playlistId, song.videoId, allowDuplicate = false)
                    when {
                        r.isSuccess -> added++
                        r.exceptionOrNull() is com.metrolist.shared.api.PlaylistSongAlreadyPresentException -> already++
                        else -> failed++
                    }
                }
            }
            onResult(added, already, failed)
        }
    }

    fun addSuggestedSong(browseId: String, song: Song) {
        val id = browseId.removePrefix("VL")
        viewModelScope.launch {
            if (withContext(Dispatchers.IO) { yt.addToPlaylist(id, song.videoId) }.isSuccess) reloadDetail(browseId)
        }
    }

    fun removeFromPlaylist(browseId: String, song: Song, onResult: (Boolean) -> Unit = {}) =
        removeFromPlaylist(browseId, listOf(song), onResult)

    fun removeFromPlaylist(browseId: String, songs: List<Song>, onResult: (Boolean) -> Unit = {}) {
        val id = browseId.removePrefix("VL")
        updateDetailSongs(browseId) { list -> list.filterNot { s -> songs.any { it.videoId == s.videoId && it.setVideoId == s.setVideoId } } }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                songs.all { s -> s.setVideoId != null && yt.removePlaylistSong(id, s.setVideoId, s.videoId).isSuccess }
            }
            if (!ok) reloadDetail(browseId)
            onResult(ok)
        }
    }

    fun reorderPlaylist(
        playlist: UserPlaylist,
        original: List<Song>,
        reordered: List<Song>,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            var ok = true
            val working = original.toMutableList()
            withContext(Dispatchers.IO) {
                for (target in reordered.indices) {
                    val song = reordered[target]
                    val from = working.indexOfFirst { it.setVideoId == song.setVideoId }
                    if (from == target || from < 0) continue
                    val successor = working.getOrNull(target)?.setVideoId
                    val set = song.setVideoId ?: continue
                    if (yt.movePlaylistSong(playlist.playlistId, set, successor).isFailure) ok = false
                    working.add(target, working.removeAt(from))
                }
            }
            reloadDetail(playlist.browseId)
            onResult(ok)
        }
    }

    fun renamePlaylist(playlist: UserPlaylist, title: String) {
        viewModelScope.launch {
            if (withContext(Dispatchers.IO) { yt.renamePlaylist(playlist.playlistId, title) }.isSuccess) {
                _playlists.update { list -> list.map { if (it.playlistId == playlist.playlistId) it.copy(title = title) else it } }
                _detailStack.update { stack -> stack.map { if (it.browseId == playlist.browseId) it.copy(title = title) else it } }
            }
        }
    }

    fun deletePlaylist(playlist: UserPlaylist) {
        viewModelScope.launch {
            if (withContext(Dispatchers.IO) { yt.deletePlaylist(playlist.playlistId) }.isSuccess) {
                _playlists.update { list -> list.filterNot { it.playlistId == playlist.playlistId } }
                loadLibrary()
            }
        }
    }

    fun toggleLibrary(browseId: String) {
        val page = _detailStack.value.lastOrNull { it.browseId == browseId } ?: return
        val state = page.library ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { yt.setPlaylistSaved(state.playlistId, !state.saved) }.isSuccess
            if (ok) {
                _detailStack.update { stack -> stack.map { if (it.browseId == browseId) it.copy(library = state.copy(saved = !state.saved)) else it } }
                loadLibrary()
            }
        }
    }

    fun removeFromLibrary(browseId: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { yt.setPlaylistSaved(browseId.removePrefix("VL"), false) }.isSuccess
            if (ok) loadLibrary()
            onDone(ok)
        }
    }

    fun toggleSubscription(browseId: String) {
        val page = _detailStack.value.lastOrNull { it.browseId == browseId } ?: return
        val sub = page.subscription ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { yt.subscribeChannel(sub.channelId, !sub.subscribed) }
            if (ok) {
                _detailStack.update { stack -> stack.map { if (it.browseId == browseId) it.copy(subscription = sub.copy(subscribed = !sub.subscribed)) else it } }
            }
        }
    }

    fun unfollowArtist(channelId: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { yt.subscribeChannel(channelId, false) }
            if (ok) loadLibrary()
            onDone(ok)
        }
    }

    // ---- Detail pages --------------------------------------------------------------------

    private val _detailStack = MutableStateFlow<List<DetailPage>>(emptyList())
    val detailStack: StateFlow<List<DetailPage>> = _detailStack.asStateFlow()

    fun openDetail(
        browseId: String,
        title: String,
        subtitle: String = "",
        thumbnailUrl: String? = null,
        type: BrowseType = BrowseType.OTHER,
    ) {
        val last = _detailStack.value.lastOrNull()
        if (last?.browseId == browseId && last.songs is UiState.Loading) return
        _detailStack.update { it + DetailPage(browseId, title, subtitle, thumbnailUrl, UiState.Loading, browseTypeOf(browseId, type)) }
        reloadDetail(browseId)
    }

    fun closeDetail(): Boolean {
        if (_detailStack.value.isEmpty()) return false
        _detailStack.update { it.dropLast(1) }
        return true
    }

    /** The newest copy of a page, for a play that should queue everything the page has loaded. */
    fun takePlaybackContext(browseId: String): DetailPage? = _detailStack.value.lastOrNull { it.browseId == browseId }

    private fun updateDetail(browseId: String, change: (DetailPage) -> DetailPage) =
        _detailStack.update { stack -> stack.map { if (it.browseId == browseId) change(it) else it } }

    private fun updateDetailSongs(browseId: String, change: (List<Song>) -> List<Song>) =
        updateDetail(browseId) { page ->
            val songs = (page.songs as? UiState.Success)?.data ?: return@updateDetail page
            page.copy(songs = UiState.Success(change(songs)))
        }

    private fun reloadDetail(browseId: String) {
        viewModelScope.launch {
            val type = browseTypeOf(browseId)
            runCatching { onIo { loadPage(browseId, type) } }
                .onSuccess { loaded ->
                    updateDetail(browseId) { loaded(it) }
                    continuePlaylist(browseId)
                }
                .onFailure { e -> if (e is CancellationException) return@onFailure; updateDetail(browseId) { it.copy(songs = UiState.Error(e.message ?: "Couldn't load this page")) } }
        }
    }

    private val pendingPlaylists = ConcurrentHashMap<String, PlaylistPage>()

    /** Loads a playlist's later pages and its suggestions after its first page is on screen. */
    private fun continuePlaylist(browseId: String) {
        val first = pendingPlaylists.remove(browseId) ?: return
        val id = browseId.removePrefix("VL")
        viewModelScope.launch {
            launch {
                val suggestions = try {
                    onIo { yt.getPlaylistSuggestions(id) }?.songs.orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                if (suggestions.isNotEmpty()) updateDetail(browseId) { it.copy(suggestedSongs = suggestions.toSongs()) }
            }
            var page = first
            while (page.hasMore && page.songs.size < MAX_PLAYLIST_SONGS && _detailStack.value.any { it.browseId == browseId }) {
                page = try {
                    val current = page
                    onIo { yt.continuePlaylistPage(current) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    break
                }
                val songs = page.songs.toSongs()
                updateDetail(browseId) { it.copy(songs = UiState.Success(songs)) }
            }
        }
    }

    private suspend fun loadPage(browseId: String, type: BrowseType): (DetailPage) -> DetailPage = when (type) {
        BrowseType.ALBUM -> {
            val album = yt.getAlbum(browseId) ?: error("Album not found")
            val saved = album.album.playlistId?.let { pid -> _libraryIds().contains(pid) || _libraryIds().contains(browseId) }
            ({ page ->
                page.copy(
                    title = album.album.title,
                    subtitle = album.album.subtitle(),
                    thumbnailUrl = album.album.thumbnail ?: page.thumbnailUrl,
                    songs = UiState.Success(album.songs.toSongs()),
                    sections = listOfNotNull(
                        shelfOf("Other versions", album.otherVersions),
                        shelfOf("More from ${album.album.artists.firstOrNull()?.name ?: "this artist"}", album.artistAlbums),
                    ),
                    description = album.description,
                    library = album.album.playlistId?.let { LibraryState(it, saved == true) },
                )
            })
        }
        BrowseType.ARTIST -> {
            val artist = yt.getArtist(browseId)
            val top = artist.topTracksSection
            val songs = top?.let { artist.sections[it] }.orEmpty().filterIsInstance<SongItem>()
            val shelves = artist.sections.filterKeys { it != top }.mapNotNull { (title, items) -> shelfOf(title, items) }
            val header = artist.sections.values.flatten().filterIsInstance<ArtistItem>().firstOrNull { (it.channelId ?: it.id) == browseId }
            ({ page ->
                page.copy(
                    title = header?.title ?: page.title,
                    thumbnailUrl = header?.thumbnail ?: page.thumbnailUrl,
                    songs = UiState.Success(songs.toSongs()),
                    sections = shelves,
                    description = header?.description,
                    subscriberCountText = header?.subscribers,
                    monthlyListenerCount = header?.monthlyListeners,
                    subscription = if (auth.isLoggedIn) SubscriptionState(browseId, header?.isSubscribed == true) else null,
                )
            })
        }
        else -> {
            // Only the first page here, so the playlist shows at once; the rest and the
            // suggestions follow in [continuePlaylist].
            val id = browseId.removePrefix("VL")
            val playlist = yt.getPlaylistPageData(id)
            pendingPlaylists[browseId] = playlist
            ({ page ->
                page.copy(
                    songs = UiState.Success(playlist.songs.toSongs()),
                    library = if (auth.isLoggedIn && editablePlaylist(browseId) == null && !id.startsWith("RD")) {
                        LibraryState(id, _libraryIds().contains(id))
                    } else {
                        null
                    },
                )
            })
        }
    }

    private fun _libraryIds(): Set<String> {
        val page = (_library.value as? UiState.Success)?.data ?: return emptySet()
        return page.shelves.flatMap { it.items }.mapNotNullTo(HashSet()) { it.browseId?.removePrefix("VL") }
    }

    // ---- Lyrics --------------------------------------------------------------------------

    private val _lyrics = MutableStateFlow<List<LyricLine>?>(null)
    val lyrics: StateFlow<List<LyricLine>?> = _lyrics.asStateFlow()

    private val _lyricsSource = MutableStateFlow<LyricsSource?>(null)
    val lyricsSource: StateFlow<LyricsSource?> = _lyricsSource.asStateFlow()

    private val _lyricsChecked = MutableStateFlow(false)
    val lyricsChecked: StateFlow<Boolean> = _lyricsChecked.asStateFlow()

    private val _lyricsEdited = MutableStateFlow(false)
    val lyricsEdited: StateFlow<Boolean> = _lyricsEdited.asStateFlow()

    private val _lyricsProviderStates = MutableStateFlow<Map<LyricsSource, LyricsProviderState>>(emptyMap())
    val lyricsProviderStates: StateFlow<Map<LyricsSource, LyricsProviderState>> = _lyricsProviderStates.asStateFlow()

    /** Metrolist's own provider name for what's showing, for the lyrics menu. */
    private val _lyricsProviderName = MutableStateFlow<String?>(null)
    val lyricsProviderName: StateFlow<String?> = _lyricsProviderName.asStateFlow()

    private data class LyricsRequest(val videoId: String, val title: String, val artist: String, val durationMs: Long, val album: String?)

    private var lyricsRequest: LyricsRequest? = null
    private var lyricsJob: Job? = null

    fun lyricsQuery(): LyricsQuery? = lyricsRequest?.let { LyricsQuery(it.title, it.artist) }

    fun loadLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        localUri: String? = null,
        fresh: Boolean = false,
        isVideo: Boolean = false,
    ) {
        val request = LyricsRequest(videoId, title, artist, durationMs, album)
        if (!fresh && request == lyricsRequest && _lyricsChecked.value) return
        lyricsRequest = request
        lyricsJob?.cancel()
        _lyrics.value = null
        _lyricsChecked.value = false
        val repo = lyricsRepo ?: run { _lyricsChecked.value = true; return }
        lyricsJob = viewModelScope.launch {
            val found = runCatching {
                withContext(Dispatchers.IO) {
                    repo.getLyrics(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                        duration = durationMs.takeIf { it > 0 }?.div(1000),
                        album = album,
                        skipCache = fresh,
                        isVideoContext = isVideo,
                    )
                }
            }.getOrNull()
            if (lyricsRequest != request) return@launch
            _lyrics.value = found?.lyrics?.let(::toLyricLines)?.takeIf { it.isNotEmpty() }
            _lyricsProviderName.value = found?.provider
            _lyricsSource.value = found?.provider?.let(LyricsSource::fromProviderName)
            _lyricsEdited.value = found?.isUserSelected == true && found.provider == "USER"
            _lyricsChecked.value = true
        }
    }

    fun refetchLyrics() {
        val r = lyricsRequest ?: return
        loadLyrics(r.videoId, r.title, r.artist, r.durationMs, r.album, fresh = true)
    }

    /** Every enabled provider's answer for a hand search, as they arrive. */
    fun searchLyrics(title: String, artist: String, onResult: (LyricsProviderResult) -> Unit, onDone: () -> Unit): Job? {
        val repo = lyricsRepo ?: return null
        val r = lyricsRequest
        return viewModelScope.launch {
            runCatching {
                repo.getProviderResultsFlow(
                    videoId = r?.videoId,
                    title = title,
                    artist = artist,
                    duration = r?.durationMs?.takeIf { it > 0 }?.div(1000),
                    album = r?.album,
                ).collect { onResult(it) }
            }
            onDone()
        }
    }

    fun useLyrics(result: LyricsProviderResult) {
        val r = lyricsRequest ?: return
        val repo = lyricsRepo ?: return
        viewModelScope.launch {
            val chosen = runCatching { onIo { repo.selectProviderResult(r.videoId, result) } }.getOrDefault(result)
            _lyrics.value = toLyricLines(chosen.lyrics)
            _lyricsProviderName.value = chosen.providerName
            _lyricsSource.value = LyricsSource.fromProviderName(chosen.provider.name)
        }
    }

    fun selectLyricsProvider(source: LyricsSource) {
        val r = lyricsRequest ?: return
        val provider = source.provider ?: return
        val repo = lyricsRepo ?: return
        _lyricsProviderStates.update { it + (source to LyricsProviderState.FETCHING) }
        viewModelScope.launch {
            val results = runCatching {
                withContext(Dispatchers.IO) {
                    repo.getProviderResults(r.videoId, r.title, r.artist, r.durationMs.takeIf { it > 0 }?.div(1000), r.album, listOf(provider))
                }
            }.getOrDefault(emptyList())
            val best = results.firstOrNull()
            _lyricsProviderStates.update { it + (source to if (best == null) LyricsProviderState.NOT_FOUND else LyricsProviderState.FOUND) }
            if (best != null) useLyrics(best)
        }
    }

    fun saveEditedLyrics(text: String) {
        val r = lyricsRequest ?: return
        val repo = lyricsRepo ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.saveCustomLyrics(r.videoId, text) }
            _lyrics.value = toLyricLines(text)
            _lyricsEdited.value = true
        }
    }

    fun resetEditedLyrics() {
        val r = lyricsRequest ?: return
        val repo = lyricsRepo ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.revertUserLyrics(r.videoId) }
            _lyricsEdited.value = false
            refetchLyrics()
        }
    }

    /** Metrolist's text (LRC, rich-sync or MLX) as the lines the Cover Glow lyrics view draws. */
    private fun toLyricLines(text: String): List<LyricLine> {
        val entries = LyricsUtils.parseLyrics(text)
        val lines = mutableListOf<LyricLine>()
        for (e in entries) {
            // The Glow lyrics find each word in the line's text and take the spaces from there,
            // so words carry no spacing and the text is rebuilt with the provider's spacing.
            val timed = e.words.orEmpty().filter { it.text.isNotBlank() }
            val words = timed.map { w -> LyricWord((w.startTime * 1000).toLong(), (w.endTime * 1000).toLong(), w.text.trim()) }
            val text = if (timed.isEmpty()) {
                e.text
            } else {
                buildString {
                    timed.forEachIndexed { i, w ->
                        append(w.text.trim())
                        if (w.hasTrailingSpace && i < timed.lastIndex) append(' ')
                    }
                }
            }
            val line = LyricLine(
                timeMs = e.time,
                text = text,
                words = words,
                sungUntilMs = e.endTime,
                alignment = if (e.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
            )
            if (e.isBackground && lines.isNotEmpty()) {
                lines[lines.lastIndex] = lines.last().copy(background = line)
            } else {
                lines += line
            }
        }
        return lines
    }

    // ---- Misc ----------------------------------------------------------------------------

    init {
        // Home and the library follow the YouTube session: the first request at launch often
        // races the session being restored or the content region being applied, and Metrolist
        // cancels a request whose session changed under it. Load again whenever it settles.
        viewModelScope.launch {
            GlobalYouTube.innerTube.sessionFlow
                .map { listOf(it.cookie, it.visitorData.takeUnless { _ -> it.regionOverrideActive }, it.dataSyncId, it.authUser, it.useLoginForBrowse, it.regionOverrideActive) }
                .distinctUntilChanged()
                .collect {
                    loadHome()
                    loadPlaylists()
                    // The library belongs to the account, so it follows a sign-in or account switch.
                    if (libraryRequested) loadLibrary()
                }
        }
        if (auth.isLoggedIn) SongLikeState.refreshLikesFromRemoteAsync()
    }

    /**
     * A YouTube call on the IO dispatcher. Metrolist cancels a request whose session changed
     * while it ran (the session being restored at launch, a sign-in, a region change); that
     * isn't a failure, so the call is made again under the new session.
     */
    private suspend fun <T> onIo(block: suspend () -> T): T {
        repeat(SESSION_RETRIES) {
            try {
                return withContext(Dispatchers.IO) { block() }
            } catch (e: CancellationException) {
                // Our own job being cancelled is a real cancellation: let it through.
                currentCoroutineContext().ensureActive()
            }
        }
        return withContext(Dispatchers.IO) { block() }
    }

    companion object {
        private const val SESSION_RETRIES = 2
        private const val MAX_PLAYLIST_SONGS = 1000
        fun browseTypeOf(browseId: String, fallback: BrowseType = BrowseType.OTHER): BrowseType = when {
            browseId.startsWith("MPRE") -> BrowseType.ALBUM
            browseId.startsWith("UC") || browseId.startsWith("FEmusic_library_corpus_artist") -> BrowseType.ARTIST
            browseId.startsWith("VL") || browseId.startsWith("PL") || browseId.startsWith("RD") || browseId.startsWith("OLAK") -> BrowseType.PLAYLIST
            else -> fallback
        }
    }
}

/** The title and artist a lyrics lookup asks with, for the menu's search fields. */
data class LyricsQuery(val title: String, val artist: String)

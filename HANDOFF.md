# Sonder: Handoff

Sonder is a personal YouTube Music client for Android, written in Kotlin with Jetpack Compose.
The UI is new (the "Cover Glow" design, option 6). Everything underneath (YouTube Music API,
playback, downloads, lyrics sources, account, settings storage) is
[BitChord](https://github.com/kushagrasinghx/BitChord). Parts of the lyrics engine, its animations
and AI translation come from Metrolist; the soft cover shadow comes from ViVi Music.

This document is for whoever picks the project up next: what exists, where it lives, how to build,
test and ship it, what the owner cares about, and what is still open.

---

## 1. Quick facts

| | |
|---|---|
| Repository | `centiox2/Music-App` (GitHub) |
| Working branch | `claude/serene-ptolemy-yoa9t4` (continues `claude/elegant-clarke-w6bo53`). No pull request has been opened |
| App name / icon | **Sonder** (renamed from "Cover Glow"); icon in `app/src/main/res/mipmap-*` |
| Application id | `com.coverglow.music` (prod), `com.coverglow.music.dev` (dev flavour) |
| Version | `1.8.1` (`build.gradle.kts`: `bitchordVersionName`, code 28); the phone shows `1.8.1-beta1` |
| SDK levels | minSdk 26, targetSdk 36, compileSdk 37 (InnerTubeX needs 37 to compile) |
| UI code | `app/src/main/java/com/music/bitchord/ui/glow/` (~13k lines, all written for Sonder) |
| Entry point | `MainActivity` → `setContent { GlowApp() }` |
| Owner's phone | OPPO CPH2727, Android 16 (API 36), ColorOS. Logs from it are full of harmless OEM noise (`UAH_JNI`, `IJankManager`, `SchedAssist`) |
| Tests | 1,107 app unit tests + 81 shared-module tests, all passing at hand-off |

### Git rules the owner set
- Commit and push only to `claude/elegant-clarke-w6bo53`: `git push -u origin claude/elegant-clarke-w6bo53`.
- **Do not open a pull request unless asked.**
- No model names or identifiers in commits or code.
- Commit messages end with the session's attribution trailer, as the existing commits do.

---

## 2. Repository layout

```
Music-App/
├── app/                      Android app (BitChord's app module + the Sonder UI)
│   └── src/main/java/com/music/bitchord/
│       ├── MainActivity.kt, BitChordApplication.kt
│       ├── ui/
│       │   ├── MainViewModel.kt     BitChord's view model (library, lyrics, home feeds…), extended for Sonder
│       │   └── glow/                ← the whole Sonder UI (see §3)
│       │       └── lyrics/          ← Metrolist lyrics engine port
│       ├── playback/               BitChord: PlaybackService (~8k lines), PlayerConnection, queue, crossfade, EQ…
│       ├── download/               BitChord: downloads, tagging, offline manifests
│       ├── data/                   BitChord data + Sonder additions (AppLog, LyricsCache, UserLyrics, LibrarySnapshot)
│       └── widget/, wear/, auth/
├── shared/                   Kotlin Multiplatform "shared" module: YouTube Music client (Innertube),
│                             lyrics providers, Http client, YtMusicRepository, models
├── sharedUi/                 Shared Compose bits (PlaybackPosition, artwork pixel helpers)
├── wearos/                   Watch app (skipped in builds with -Pbitchord.bundleWear=false)
├── native/                   Native code BitChord uses
└── HANDOFF.md                this file
```

The old BitChord UI was removed in the first round. `ui/` now holds only `MainViewModel.kt`,
`glow/` and `performance/`.

---

## 3. The Sonder UI (`ui/glow/`)

| File | What it is |
|---|---|
| `GlowApp.kt` | Root composable: tabs, page stack (with a `SaveableStateHolder` per page), mini player (swipe gestures, cover-tinted colour, progress line), full-player sheet, toasts, multi-select bar, crash notice at launch, `fractionOf()` helper |
| `GlowState.kt` | Shared UI state and actions: `Route` (navigation), `PlayerPane`, toasts, `push/pop/selectTab`, `openArtistOf/openAlbumOf`, likes (`LikedSongsCache`), multi-select (`LocalSelectionPool`, `LocalSelectionPlaylist`), `syncAccount`, song menu state |
| `GlowTheme.kt`, `GlowPrefs.kt` | Colours/typography (Inter + Archivo for the artist page) and Sonder-only preferences (liquid background, shadow strength, glow intensity, swipe on mini player, auto-sync…) |
| `GlowComponents.kt` | Shared pieces: `Cover`, `SquareCover`, `SongRow`, `TrackRow`, `GlowSheet` (takes an optional colour), `playerSheetColor()`, `DownloadedBadge`, `DownloadedMark`, `isFullyDownloaded()`, chips, cards, dialogs |
| `GlowArt.kt` | `ArtImage` (YouTube thumbnail candidates, HD fallbacks), `artCandidates()`, `coverShadow()` (soft ViVi-style shadow; draws only *outside* the shape) |
| `GlowMotion.kt` | `pressScale`, `staggeredEntrance`, `popOnChange`, `rememberReduceMotion` |
| `GlowPalette.kt` | Cover colours: `CoverPalette(colors, weights)`, k-means in OKLab, `ArtworkPalettes` cache, `rememberGlowPalette`, `miniPlayerTint` |
| `GlowMesh.kt` | Colour-mesh background (weighted blobs): used when the cover isn't the source of colour, and on Android 11 and older |
| `LiquidArtwork.kt` | Apple-Music-style liquid background built from the cover itself (§5.2) |
| `PlayerScreen.kt` | Full player: portrait, landscape and tablet layouts; `PaneSwitcher` (cover/lyrics/queue); artwork; title row; seek bar; controls; pane bar; queue pane; lyrics pane; `PLAYER_ART_PX` |
| `HomeScreen.kt` | Home feed, inline mood chips, quick picks, downloads strip |
| `SearchScreen.kt` | Search, typeahead, results, browse (moods/charts/releases) |
| `LibraryScreen.kt` | Library tabs (playlists, songs, albums, artists, downloads), Liked songs, Downloads page, History |
| `DetailScreen.kt` | Album/playlist pages and the redesigned artist page (Archivo font, `overlapAbove`) |
| `EditPlaylistScreen.kt` | Reorder/remove/rename a playlist |
| `Sheets.kt` | Song menu, save-to-playlist, new playlist, sleep timer, song details |
| `LyricsMenu.kt` | Lyrics menu (Metrolist style): source picker, refetch, edit, offset, translation |
| `DevicesScreen.kt` | Output devices, Listen Together, volume slider |
| `SettingsHome.kt` | Settings home: account, area rows (Appearance, Playback & audio, Lyrics, Library & downloads, Scrobbling, Privacy & backup, Performance, Logs) and a search over every setting |
| `SettingsScreens.kt`, `SettingsMore.kt`, `SettingsLyrics.kt` | Settings sub-pages (theme, playback, storage, lyrics, translation, privacy, backup, Last.fm/ListenBrainz…) |
| `LogsScreen.kt` | Settings → Logs list and the log viewer |
| `SignInScreens.kt` | Onboarding and sign-in |
| `lyrics/GlowLyrics.kt`, `LyricsLine.kt`, `LyricsModel.kt` | Metrolist lyrics view: word/syllable sync, background vocals, scrolling, selection/share |
| `lyrics/LyricsTranslator.kt` | AI translation (Google default; OpenRouter, DeepL and others) |

### Navigation
- `GlowState.stack: List<Route>` on top of the selected tab (`tab`). `push()` ignores a duplicate
  of the current page. Back pops; at a tab root, back closes the player and selection first.
- Routes: `Detail`, `Discography`, `Mood`, `EditPlaylist`, `Explore`, `Liked`, `Downloads`,
  `History`, `Settings*`, `Equalizer`, `JoinSession`, `SettingsLogs`, `LogView(path, title)`.
- Full-screen pages that hide the mini player and tabs are listed in `chromeHidden` in `GlowApp.kt`.
  Add new full-screen routes there.
- The player is a separate sheet (`state.playerOpen`), with `state.playerPane` ∈
  `NOW_PLAYING | QUEUE | LYRICS`.

---

## 4. How the UI talks to BitChord

- `MainViewModel` (BitChord's, extended) is the data layer for screens: home feeds, explore,
  library (`LibrarySnapshot` persisted on disk, loaded on IO), lyrics (`loadLyrics`,
  `refetchLyrics`, provider selection, edits), playlists (`removeFromPlaylist` is optimistic).
- `GlowState.actions` is BitChord's `PlaybackActions`: play lists, shuffle, radio, queue edits,
  downloads.
- `PlayerConnection` turns the Media3 `MediaController` into `PlayerState` (song, queue, duration…)
  and a `PlaybackPosition`. Position is polled every 500ms while playing and only while the app is
  in the foreground.
- `PlaybackService` (BitChord) owns ExoPlayer, the media session, the queue
  (`BoundedContextRequests`, `QueueWindow`, autoplay), crossfade, EQ, scrobbling and casting. It runs
  in the **same process** as the UI, so a crash in it closes the app.
- Settings live in BitChord's `AppSettings` (shared module) plus `GlowPrefs` for Sonder-only
  settings.

---

## 5. Feature notes, by area

### 5.1 Player layout (owner-approved; don't move things casually)
The owner supplied a reference picture and is particular about positions. Portrait layout (inside
`PortraitPlayer`, in dp):
- Header, then `Spacer(weight 1)` (spare height goes **above** the cover), cover (full width,
  square), **30** gap, title row, **26** gap, seek bar, **25** gap, controls, **32** gap, pane bar.
- Bottom space under the pane bar: `max(12, 50 − navigation-bar inset)`, so the bar sits about
  50dp off the bottom edge counting the system navigation area. The owner likes where the bottom
  bar sits.
- On a 390×844dp screen this matches the reference within about 2dp (cover 124–474, seek ~588,
  controls ~675, bar 742–788).
- The title row has heart (when signed in) and ⋯ on the right. The cover does **not** shrink when
  paused; the owner asked for that to be removed.

### 5.2 Liquid background (`LiquidArtwork.kt`)
Built from the owner's research note on Apple Music's web player, using the values recovered from
the reconstructed implementation:
- Four copies of the cover at 125/80/50/25% of the **long** side of the screen (the original uses
  width on landscape). They rotate at +0.003, −0.008, −0.006 and +0.004 rad per 30fps tick; the two
  small ones also orbit.
- **Twist** (AGSL `RuntimeShader`, PixiJS TwistFilter, angle −3.25, radius 0.7 × long side), then
  **blur** (σ ≈ long side ÷ 11, tile mode CLAMP), then **saturation** (1.9, below the original's
  2.75 so white text stays readable). Dark mode then scales to 0.82; light mode lifts towards white.
- Rendered at **¼ resolution** and scaled up (`SCALE = 4`). Ticks at ~30fps, sleeping between
  ticks.
- Android 13+: full pipeline. Android 12: no twist. Android 11 and older: `GlowMesh` fallback.
- The cover cross-fades over 1.4s when the song changes; the old cover stays until the new one has
  loaded. `LiquidCovers` caches the decoded 200px covers and the clock.
- A light scrim on top (0.12 → 0.18 → 0.7 down the screen) keeps the controls readable.
- **Not verifiable in tests:** Robolectric ignores `RenderEffect`, so the background renders as a
  flat colour in screenshots. A Python simulation (`scratchpad/liquid-preview.png` at the time)
  was used to tune it. Check changes on a device.
- When "colour from artwork" is off, `GlowMesh` draws a fixed colour instead.

### 5.3 Cover shadow and pane switching (much iteration; read before touching)
- `coverShadow()` draws a `setShadowLayer` round rect with `clipOutPath(outline)`, so **only the
  shadow outside the cover** is drawn. Drawing the filled shape made a dark square show through
  the cover whenever it faded or hadn't loaded. Paint and path are cached in `drawWithCache`.
- `PaneSwitcher` (in `PlayerScreen.kt`) replaced `AnimatedContent`, because AnimatedContent clips
  each pane to its bounds during a switch and the cover is exactly as wide as the pane, so its side
  shadows vanished mid-switch. The switcher:
  - fades panes with `graphicsLayer { alpha; compositingStrategy = ModulateAlpha }`, so there is no
    offscreen layer;
  - extends each pane's layer by `PANE_MARGIN` (20dp) on both sides and puts that margin inside the
    pane, so the clip edge is the screen edge;
  - uses plain `Animatable`s and always ends with only the selected pane composed.
- Tests: `GlowScreenshotTest.paneSwitchFrames` measures the side-shadow darkness frame by frame
  and fails if it is cut off; `paneSwitchSettles` checks only the new pane remains afterwards.

### 5.4 Colours from the cover
- `coverPalette()` runs k-means (k=6) in OKLab on a 64px decode, merges near-identical clusters and
  drops colours under 1.5%. The weights are real proportions; the owner wanted accurate colours,
  not boosted ones.
- `miniPlayerTint()`: the mini player and the menus opened from the player (song menu, lyrics menu)
  take the cover's dominant colour at fixed lightness (0.2 dark / 0.86 light).

### 5.5 Images
- `Cover()` fetches at about 1.25× its on-screen pixel size (120–544px) unless `px` is given. List
  rows used to download full-HD video frames.
- The playing song's cover is fetched at `PLAYER_ART_PX` (1080) everywhere it appears (mini player,
  full player, lyrics header), so opening the player finds it already in memory.
- `artCandidates()`: YouTube video thumbnails fall back maxres → hq720 → sd → hq (≤200px rows use
  mq/hq).

### 5.6 Lyrics (Metrolist KMP port, latest round)
The lyrics are now Metrolist KMP's own code, under `app/src/main/java/com/metrolist/shared/`
(same packages as upstream, so later Metrolist changes can be copied over file by file):
- **View and effects:** `ui/components/lyrics/` (LyricsView, Lines, the word styles in `words/`:
  Apple, Braccato, Expressive, Simple, None; glyph glow masks, progressive blur, plus-lighter,
  spring scroll, interval indicator). Shown by `LyricsPane` in `PlayerScreen.kt` inside
  `MetrolistTheme` (Material colours taken from Sonder's palette).
- **Menu and dialogs:** `ui/menu/` (LyricsMenu, Choose lyrics, Search) and `LyricsOffsetEditor`,
  fed by `ui/glow/LyricsMenu.kt`. Per-song timing offsets are kept in `metrolist_lyrics_offsets`.
- **Fetching:** `api/lyrics/*Provider.kt` + `LyricsClient`, and `repository/SonderLyricsRepository`
  (Metrolist's `getLyrics`: user edit → saved copy → sources in Metrolist's order, 10 s each, a
  week-long saved miss; files in `filesDir/metrolist_lyrics`). YouTube lyrics/captions go through
  Sonder's own Innertube (`SonderYouTubeLyrics`). **Lyprio** (Metrolist's signed service) is off
  unless `LYPRIO_BASE_URL` and `LYPRIO_HMAC_KEY` are given at build time.
- **State:** `ui/glow/lyrics/SonderLyricsSession.kt`, owned by `MainViewModel` (`lyricsState`).
  `vm.lyrics` (BitChord's model) is derived from it for translation and the editor.
- **Settings:** `settings/Settings.kt` holds Metrolist's lyrics preferences (Compose state, prefs file
  `metrolist_lyrics`); pages in `ui/glow/SettingsLyrics.kt`. Romanization uses glyphmind (JitPack).
- Resources, icons and a few Metrolist UI helpers are small adapters (`generated/resources/Res.kt`
  is English text from Metrolist's strings; `SonderCompat.kt`, `PopupVisibility.kt`, etc.).
- Material3 is pinned to 1.5.0-alpha18 (expressive APIs; later builds need AGP 9.1).
- Live check: `LYRICS_LIVE=1 ./gradlew :app:testDevDebugUnitTest --tests '*MetrolistLyricsPortTest*'`.

The notes below describe the previous (Sonder-built) lyrics engine, kept for history.

### 5.6a Lyrics (previous engine)
- Engine: Metrolist port (`ui/glow/lyrics`). Word and syllable sync, background vocals,
  auto-scroll, tap to seek, selection and share.
- **Parsing is Metrolist only.** `lyrics/MetrolistLyricsParser.kt` is a verbatim port of Metrolist's
  `LyricsUtils`. Provider results are written out as Metrolist's rich-sync LRC
  (`LyricsModel.toMetrolistText()`) and read back by `MetrolistLyrics.parseLyrics`; BitChord's own
  syllable split and guessed background vocals are no longer used (they caused the jumpy animation).
- **Fetching** (`MainViewModel.fetchInOrder`): every enabled provider is asked at once, and
  answers are taken strictly in the user's order (a lower one wins only after everything above it
  missed or passed its 8s; 25s in all). One-at-a-time, as Metrolist does it, let a slow top source
  hold lyrics up for 8s each. Each lookup logs `lyrics for <id>: <source> … order …` (tag `Sonder`).
- The cache records the order a result was found under (`LyricsCache.Saved.order`, or `picked` for
  a hand-picked provider); found under another order, it's only a fallback while the sources are
  asked again. A downloaded file's embedded lyrics are used offline, and as the fallback online.
  Changing the order or "prefer word-synced" triggers a new lookup. The query comes
  from `data/LyricsQuery.kt`: bracketed parts and "official video" words go, and for a music video
  (or a "VEVO" / "- Topic" channel) the artist is taken from an "Artist - Title" title, since the
  uploader isn't the artist.
- **Manual search:** lyrics menu → "Search lyrics" (`LyricsSearch` in `LyricsMenu.kt`): edit title
  and artist, every enabled provider answers in parallel, tap a result to use and cache it.
- Added NetEase (line sync only; its word-sync API is encrypted). SimpMusic and Megalobiz are dead
  upstream.
- **Cache:** `data/LyricsCache.kt` saves the found lyrics (with word timing) per videoId to
  `filesDir/lyrics_cache` (JSON, max 3,000 files, least recently used pruned). Read before the
  network, so lyrics show instantly and offline. "Refetch" in the lyrics menu bypasses it; picking a
  provider by hand overwrites it. Settings → Storage → "Clear saved lyrics".
- User edits: `data/UserLyrics.kt` (`filesDir/lyrics_edits/*.lrc`) win over everything.
- Lyrics are only looked up once the player has been opened (`lyricsWanted` in `GlowApp`), to keep
  launch light.
- Performance: inactive lines read the position through a lambda and only update inside their own
  time window (`snapshotFlow`, clamped). Don't pass the per-frame position as a parameter again; it
  rebuilt every visible line on every frame.
- Source order screen: the ↑/↓ arrows move within the *shown* list (`moveSource` in
  `SettingsScreens.kt`). The stored order also holds sources the screen hides; moving within that
  list swapped with hidden ones, so taps seemed to do nothing.

#### Word-by-word animation: what was wrong and what fixed it (latest rounds)
The owner reported, in turn: inaccurate and skipping → stall then catch-up → lines centred late →
stall again. Each cause, in order:
1. **Word ends lost.** Metrolist's rich-sync format gives a word no end; it lasts until the next
   stamp, so a word before a pause stayed lit through the silence (up to ~1s late). Fix:
   `metrolistLine` writes a bare stamp `<end> ` after any word followed by a gap of 60ms or more.
   Metrolist's parser reads it as that word's end and adds no word. Word ends now match the sources
   exactly.
2. **Position from the MediaController.** It only estimates between session updates; corrections
   jumped. `playback/LivePosition.kt` reads the service's own ExoPlayer (same process, main
   thread), only when it's on the same media item and not casting. `PlayerScreen` passes it as the
   lyrics' `positionProvider`, falling back to the controller.
3. **Stepped position.** Even the player's position moves in steps (more so on Bluetooth).
   `LyricsClock` (bottom of `GlowLyrics.kt`) is the one clock every line reads: normal speed
   between readings, eases into differences (`EASE` 0.08 a frame), never backwards or stopped (a
   lead is closed at no less than half speed), jumps only on a seek (over 1.5s). Each active
   line's own interpolation loop was removed; lines read `currentPosition()`.
4. **Centred late.** The follow logic waited for the centred line to stop being active, and a
   held last word often runs into the next line. It now follows any newer line that has begun,
   and looks `SCROLL_LEAD_MS` (400ms) ahead, since the scroll takes ~0.75s.
5. **Dropped frames as a line starts** (latest; *not yet confirmed on the phone*). Each line near
   the current one measured every letter (~40 `TextMeasurer.measure` calls) in one frame when it
   came within three lines, which is exactly when the next line starts. Letters are now measured
   six per frame in a `LaunchedEffect` (`LETTERS_PER_FRAME`); until ready, the line uses the
   whole-line word highlight. The line fade's alpha is read only at draw time (`lineColor` is a
   lambda), so the 250ms fade no longer rebuilds nearby lines every frame.

**Tools for this:** `LiveWordSyncProbe` (app tests, opt-in: `LYRICS_PROBE=<file>`) fetches real
lyrics for three songs from every word-synced source, runs them through `toLyricsEntries`, and
reports word timing mismatches, line overlaps, a 60fps replay of the follow logic (skipped lines,
how early each scroll starts). `LyricsClockTest` covers the clock; `MetrolistLyricsTest` covers the
gap markers.

### 5.7 Library, playlists, downloads
- Library loads from a disk snapshot first, then refreshes; pull to refresh syncs. Auto-sync runs
  after the app returns from the background if 15 minutes have passed (setting).
- Liked songs: full list cached in `LikedSongsCache`, so the count is exact. It has search and the
  shared sort menu, and glows with its own white tile (`GlowScreen(glowColor = …)`).
- **Playlist pages** (not albums) use `CollectionHeader` (`Collections.kt`), the Liked songs layout:
  cover beside the title, then sort, download, save, ⋯, shuffle and Play in one row. The count
  YouTube puts in the subtitle is dropped (`subtitleWithoutCounts`), so "2 tracks" and "2 songs"
  no longer both show. Sorting (`SongOrder`) plays the sorted list; the default order keeps the
  page's own queue context.
- Library → Playlists: sort menu (recent, A–Z, Z–A, downloaded first), grid/list, filters (All,
  Pinned, Downloaded). Sort and layout live in `GlowPrefs`, not state inside a lazy item.
  **Pinning:** only from a playlist's ⋯ menu (Library row or the playlist page); long-press does
  nothing. Pinned ones show in their own PINNED group (`GlowPrefs.pinnedPlaylists`).
- Library → Playlists follows the "Refined list" design (`playlistsTab` in `LibraryScreen.kt`):
  cards, one toolbar (All · Pinned · Offline, ↓↑ sort, +, grid), PINNED / ALL PLAYLISTS groups,
  64dp rows with a ⋯ menu (`PlaylistMenuSheet`).
- Playlist covers are kept in `files/playlist_covers` (`data/PlaylistCovers.kt`) and refreshed
  only in `MainViewModel.fetchLibrary` (a library read from YouTube) when a cover URL changed.
- The full Liked songs list is saved to `files/liked_songs.json` (`LikedSongsCache.init`), so
  offline shows all of it, not the library's first 100.
- Downloads page: "Delete all downloads" with a confirmation (`Downloads.deleteAll`).
- Song rows show a small heart for liked songs (`LikedMark` in `SongRow`), except on Liked songs
  (`LocalShowLikedMark`). `likeStatuses` now includes the full liked list, not only its first page.
- Multi-select by long-press, with a bottom selection bar (add to playlist, remove from your
  playlist, queue).
- Songs tab and Downloads page are **one lazy item per song**. They used to compose the whole
  library at once; keep it that way.
- Lists with remote keys drop duplicates (`distinctBy` with the key). A duplicate key crashes a
  `LazyColumn`, and YouTube does send duplicates.
- Fully downloaded playlists and albums show `DownloadedBadge` (top-right of the cover) in Library
  list and grid, on the detail page and on Liked songs. `isFullyDownloaded()` requires **every
  track on disk**, not merely requested. Downloaded songs show `DownloadedMark` (download icon), not
  ticks.

### 5.8 Queue
- The queue pane shows Earlier / Up next / Rest of playlist from BitChord's bounded-context
  snapshot. Swipe to remove (no red background at rest). Shuffle covers the whole playlist
  (`QueueShuffle` moves earlier items behind the current song first). "Play next" was removed from
  the player's own menu; "Add to" works.

### 5.9 Mini player
- Tap opens the player. Swipe up opens it, swipe sideways skips, and swipe **down stops playback
  and clears the queue** (`controller.stop(); clearMediaItems()`). The swipe can be turned off in
  settings.
- The progress line is its own small composable (`MiniProgress`) that only redraws.
- **Crash fixed in the last round:** with the queue empty, the player's container is 0 tall, and
  the drag effects divided by its height (0 ÷ 0 = NaN corners). Always use `fractionOf(part, whole)`
  for size-relative maths in `graphicsLayer`.

- Colour: `miniPlayerTint` uses `coverAccent()` (the dominant colour unless it is a backdrop:
  greyish, near black or near white; then the most vivid colour with a real share). The old tint is
  kept until the new cover's palette is ready. Play/pause is a bare icon; a heart replaced "next".

### 5.8a Download and streaming quality
- Settings → **Audio quality** (`StreamingQualityScreen`, route `SettingsPlayback`) has Wi-Fi,
  mobile data and **Downloads** sections. Download quality used to be a row on Storage that
  stepped to the next option on each tap; one tap from the default (Lossless) left downloads on
  Standard. The Storage row now opens this page.
- Standard's ceiling is 128kbps, but YouTube's Opus comes at about 50/70/160kbps, so Standard means
  ~70kbps (the label says so). High and Lossless take the best rung (~130–160kbps Opus on YouTube).
  Streaming Medium/High/Lossless also reach YouTube's best; High and Lossless try JioSaavn and
  add-ons first when those sources are enabled.
- The log line `downloading <id> as .webm (<kbps> …, <Quality>)` shows what a download used.

### 5.9a Other screens
- **Listen together** has its own page (`Route.ListenTogether`, `ListenTogetherScreen` in
  `DevicesScreen.kt`), opened from a button in Home's top bar (green dot while a session is live)
  and from a row in the devices sheet.
- **Cover glow:** `glowVisible()` lifts each glow colour into a visible lightness (keeping its hue),
  so dark covers glow too; before, near-black colours were drawn at the page's own lightness.
- **Artist page:** "Latest release" picks the newer of the first album and first single by the
  year in their subtitles (`latestRelease`); singles used to always win.
- **Light mode** has its own palette (`LightGlowColors`): bright cool page, solid grey text, white
  sheets and bars, Sonder teal for primary controls. The status/navigation bar icons now follow
  the app's theme rather than the phone's.

### 5.10 Networking (shared module)
- `shared/.../data/Http.kt`: one OkHttp client shared by Innertube and ExoPlayer. **1-minute
  keepalive, 15s HTTP/2 pings**, and `Http.onNetworkChanged()` evicts idle connections.
  `BitChordApplication.watchNetworkChanges()` calls it, plus `Innertube.onNetworkChanged()`, when
  the default network changes. Without this, a connection that died while the phone slept or
  changed network was reused until the app was force-stopped (Home, artist pages and search hung).
- `Innertube.ensureSessionScope()`: every signed-in request first needs the account's "session
  scope", which comes from reading `music.youtube.com` (it matters for brand channels; the owner
  uses one). It now:
  - reads in the background (`scopeJobs`) with a 20s limit;
  - makes callers wait at most **1.5s** (`SCOPE_WAIT_MS`), using `join`, not `await`;
  - remembers a failure for 60s;
  - resets on network change or sign-in;
  - logs `session scope: …` with timings.

  Tests are in `shared/src/jvmTest/.../innertube/SessionScopeTest.kt`; the test seam is
  `shellPageForTest`.
- Explore no longer fetches artwork per mood/genre (it was about 50 requests at launch for pictures
  Sonder never shows).

### 5.11 Logging and crash reports (`data/AppLog.kt`, `LogsScreen.kt`)
- `AppLog.install()` runs first in `BitChordApplication.onCreate()`:
  - starts `logcat --pid=<own pid> -f filesDir/logs/session.log -r 1024 -n 3` (rotating, about 4MB);
  - renames the previous launch's files to `previous-session.log*`;
  - installs an uncaught-exception handler that writes `logs/crashes/crash-<time>.txt` (stack trace
    plus the last 800 log lines), keeps 10, and flags it for the next launch.
- `DebugLog.sink` (the shared module's logging) now writes to logcat on **all** builds (it was debug
  only), so YouTube client and lyrics activity appears in the log. The tag is `BitChord`.
- `AppLog.event()` lines (tag `Sonder`) mark navigation, tabs, song menus and the mini-player
  swipe-away.
- Settings → Logs lists This session / Last session / crashes; the viewer colours by level and can
  copy or share. Sharing writes to `cache/shared/` and goes through the app's FileProvider
  (`${applicationId}.fileprovider`).
- After a crash, the next launch shows "Sonder closed unexpectedly last time" with **View log**.
- **How to debug a field report:** ask the owner for Settings → Logs → (crash or Last session) →
  share. Errors from OEM tags (`UAH_*`, `IJankManager`, `SchedAssist`, `OplusBracketLog`) and GMS
  phenotype are noise.

---

## 6. Building and shipping an APK

```bash
# Release build (skip the watch app, which is slower and isn't needed)
./gradlew :app:assembleProdRelease -Pbitchord.bundleWear=false
# Output: app/build/outputs/apk/prod/release/app-prod-<abi>-release-unsigned.apk
```

Kotlin may print `e: … metadata version` lines during the release build; they are non-fatal.

**Signing (update).** The owner kept the key: `coverglow2.jks`, alias `coverglow`, certificate
SHA-256 `07:14:CC:5C:…:94:0B`. Ask them to upload it with its password file; never commit either.
Sign with `apksigner sign --ks coverglow2.jks --ks-key-alias coverglow --ks-pass file:password.txt`.

**Signing (original note).** The APK the owner installs is signed with a self-made key that lived in the session's
scratch folder: `signing/coverglow.jks`, with the password in `signing/password.txt`. **That folder
is temporary and won't survive the container.** If the key is lost, a new key means the owner must
uninstall the old app before installing (Android rejects updates signed with a different key), and
the app's data is lost with it. Ask the owner whether they kept a copy of the key, or agree on a new
one and keep it somewhere durable (not in the repo).

```bash
BT=$(dirname "$(find / -name zipalign -type f 2>/dev/null | head -1)")
$BT/zipalign -f 4 app-prod-arm64-v8a-release-unsigned.apk aligned.apk
$BT/apksigner sign --ks coverglow.jks --ks-pass file:password.txt --out Sonder-arm64-v8a.apk aligned.apk
$BT/apksigner verify Sonder-arm64-v8a.apk
```
The owner's phone is arm64; send `Sonder-arm64-v8a.apk`.

---

### Setting up an SDK in a fresh cloud session
No SDK is preinstalled. What worked:
```bash
# command-line tools from dl.google.com into /opt/android-sdk/cmdline-tools/latest, then:
sdkmanager --sdk_root=/opt/android-sdk "platforms;android-37.0" "build-tools;37.0.0" "platform-tools"
# AGP 8.10 looks for "android-37" and can't read the newer package.xml: copy the folder to
# platforms/android-37, set AndroidVersion.ApiLevel=37 in its source.properties, delete its package.xml.
echo "sdk.dir=/opt/android-sdk" > local.properties
```
For the release build (native code) also install `"ndk;27.0.12077973" "cmake;3.22.1"`.

Maven Central answers 429 from these machines. A Gradle init script in `~/.gradle/init.d/` that
puts `https://maven-central.storage-download.googleapis.com/maven2/` first in the settings,
plugin and buildscript repositories fixes it for good (not committed; container-only).
Without it: build with `--max-workers=1`, retry, and fetch large jars
(Robolectric's `android-all-instrumented`) from `maven-central.storage-download.googleapis.com`
into `~/.m2/repository`, then run tests with `-Drobolectric.offline=true`.

`ReviewScreenshotTest` (opt-in, `REVIEW_SHOTS=/dir`, optionally `VIVI_BACKUP=/path`) renders
Library, Statistics, Backup and Downloads, and checks a ViVi import adds exactly its plays once.

## 7. Tests

```bash
./gradlew :app:testDevDebugUnitTest          # ~1,085 tests (Robolectric), ~5–8 min
./gradlew :shared:jvmTest                    # 81 tests
```

### Screenshot harness (`app/src/test/.../ui/glow/GlowScreenshotTest.kt`)
Gated by an environment variable; renders real screens with Robolectric:
```bash
GLOW_SHOTS=/some/dir ./gradlew :app:testDevDebugUnitTest --tests '*GlowScreenshotTest*' --rerun
```
- Phone size 390×844dp xxhdpi; long settings pages use `w400dp-h1900dp-xhdpi`.
- `launch(playing, light, positionMs, route, …)` sets up the app with a fake `PlayerState`
  (`playerOverride`); reduce-motion is on so frames are still.
- Images load from the real network (they can arrive late, so compare carefully).
- **Quirks learned the hard way:**
  - `shot()` can capture a stale frame after a switch. For anything timing-sensitive, hold the clock
    (`mainClock.autoAdvance = false`, `advanceTimeBy`) and use `shotNow()`, which waits for idle. The
    UI tree (`onAllNodes(...)`) is the reliable source of truth.
  - `RenderEffect` (blur/twist) isn't rendered, so the liquid background is a flat colour.
  - Robolectric tests need `@ConscryptMode(ConscryptMode.Mode.OFF)`.
  - Run the lyrics screenshot last in a test: the lyrics frame loop stops Compose from going idle.

### Regression tests worth knowing
| Test | Guards |
|---|---|
| `ui/glow/PinnedPlaylistsPrefTest` | pins stored as a string set (Codebuff's build) don't crash launch |
| `ui/glow/LyricsOrderTest` | source reordering; cache records the order |
| `ui/glow/lyrics/LyricsClockTest`, `MetrolistLyricsTest` | lyrics clock; word ends and gap markers |
| `ui/glow/CollectionHelpersTest` | latest release (album vs single by year); subtitle counts dropped |
| `paneSwitchFrames`, `paneSwitchSettles` | side shadows during pane switches; old pane removed afterwards |
| `queueEmptiedWithThePlayerOpen`, `miniPlayerSwipeAwayEmptiesQueue` | the NaN-corner crash; the UI surviving an emptied queue |
| `playback/StopAndClearTest` | the real `PlaybackService` survives stop + clear |
| `data/AppLogTest` | crash report written and offered once; rotated logs read in order |
| `data/LyricsCacheTest` | word timing survives the cache round trip |
| `CoverPaletteTest` | colour proportions (90/10, 60/30/10) |
| shared `SessionScopeTest`, `SharedHttpClientTest` | failed/hanging/slow session reads; pings configured |

---

## 8. What the owner cares about (preferences gathered over the project)
- **Exact visuals.** They send screenshots and reference images. Match positions and gaps
  precisely; keep the cover and the bottom bar where they are unless asked.
- **Colour accuracy.** Backgrounds and tints should reflect the cover's real colours and
  proportions.
- **Smoothness.** No pop-in (image before shadow, colour flashes), no clipped shadows, fast startup.
- **Verify before building.** After a fix "didn't work" they asked that issues be confirmed solved
  before an APK is built. Reproduce with a test or frame capture first, and prove the test fails
  without the fix.
- Short, plain explanations of causes, then what changed.

---

## 9. Open items and known limitations

**Unverified on a real device (no emulator was available):**
- The last lyrics fix (letters measured over several frames, fade read at draw time). The owner
  still saw a stall-then-catch-up as a line starts before it. If it persists, ask whether it
  happens on every line and whether automix was mixing, and profile on the phone (Developer
  options → Profile HWUI rendering).
- Liquid background look and performance (AGSL twist, blur), light-mode tone.
- Pane-switch shadows with the liquid background on.
- Effect of the network fixes (pings, eviction, 1.5s session wait) on the owner's phone. The next
  log will show `session scope: read in Nms` or why it failed.

**Known issues and ideas not done:**
0. **Automix analysis threads.** The owner asked about 8 threads. ONNX Runtime splits work evenly
   across intra-op threads, so on big.LITTLE phones more than the big-core count is usually no
   faster. Offered: an 8-thread test option plus a per-track analysis-time log; not done yet.
1. **Slow first frame at launch.** The owner's log shows `Skipped 55 frames` / `Davey! 1405ms`:
   about 1.4s of main-thread work before the first frame. Not investigated. Start with
   `BitChordApplication.onCreate()` (many `init` calls) and the first composition of
   `GlowApp`/Home; profile with a release build.
2. **Why the session read is slow** on the owner's network is unknown (see above).
3. NetEase lyrics are line-synced only; SimpMusic and Megalobiz are dead.
4. Tablet and landscape layouts are functional but much plainer than portrait.
5. The home-screen widget still has BitChord's design.
6. Wear OS app: not built or tested in this project (`-Pbitchord.bundleWear=false`).
7. The Robolectric `shot()` stale-frame issue (test harness only).
8. Lint: about 90 `UnsafeOptInUsageError` (Media3 `@UnstableApi`) in BitChord code. Annotation
   hygiene only, no runtime effect.

**Feature backlog** (the engine already supports these; each mostly needs UI). The owner was
offered this list and hasn't chosen yet:
- Animated covers, "Canvas" (`data/canvas/*`: Spotify, Apple, Tidal), animated artist art
- Discord status (`data/discord`, `presence`)
- On-device music library (`LocalMediaRepository`)
- WebDAV backup / SMB network folders (`data/webdav`, `data/smb`)
- Other sources: JioSaavn and add-ons (`data/sources`)
- In-app updates (`AppUpdateChecker`)
- New ideas: music-video mode, Sonder-style widget, sleep-timer fade-out, smarter queue, full-screen
  karaoke lyrics, lyric image cards, offline mode switch, auto-download liked, Android Auto polish,
  app-icon shortcuts, double-tap cover to like.

---

**Playback fixes this round** (`PlaybackService.kt`, `StreamResolver.kt`):
- Download: a song with no Opus stream falls back to AAC, then the playback stream ("No
  downloadable audio" in the owner's log).
- Offline: when a song can't play offline, playback jumps to the next downloaded or cached song not
  heard in the last 30, or appends a shuffled mix of up to 20 saved songs; it used to loop the same
  few.
- Quality: the track selector forces the highest bitrate the format offers. `TrackLog` now writes
  to logcat on all builds, so the in-app log shows the chosen stream and bitrate.
- Automix was reviewed against the log: transitions ran without errors (DJ cues enter the next
  song around 16s in, tempo matched about 2–3.5% with pitch kept). Nothing changed.

**Codebuff commits.** Another tool pushed `b5aa563` and `ccef359` to this branch while this work
was in progress; they rebuilt many of the same screens. The owner chose this version:
`bf6007b` is a merge with strategy `ours`, so those commits are in the history but none of their
changes are. Their build stored `pinned_playlists` as a string set; `GlowPrefs.readPinned` reads
either form (that mismatch crashed the app at launch until `6dc1972`).

### 5.12 Statistics, backup, shuffle, search (round on `claude/serene-ptolemy-yoa9t4`)
- **Statistics** (`StatisticsScreen.kt`, `Route.Statistics`, `Route.StatsList`): Overview and
  Detailed after the owner's designs; data from `data/stats/StatsReport.kt`, which reads
  BitChord's `ListeningStats` buckets. Plays per hour (`StoredBucket.hourPlays`) are counted
  from this round on; older months show time per hour instead.
- **Backup** (`data/SonderBackup.kt`, Settings → Backup & restore): settings, statistics,
  history, edited lyrics. Restores older Sonder settings files and BitChord backups.
- **Shuffle:** `QueueWindow` used a fixed seed, so album/playlist shuffle repeated the same
  order. `startBoundedContext` and the shuffle toggle now pass a fresh seed.
- **Search:** editing the text on the results page returns to the suggestions view
  (`editing` in `SearchScreen`).
- **BitChord:** our engine is BitChord's 2026-10-15 tree; ten upstream fixes up to v1.9 were
  ported (see that commit). v1.9's big features (bit-perfect USB, loop mix, podcasts, video,
  download/audio-quality refactors) were not: they need native code, Gradle and resource changes
  and upstream UI. Upstream clone: `github.com/kushagrasinghx/BitChord`, compare from `fea57eba`.
- **ViVi Music import** (`data/stats/ViViImport.kt`): reads `song.db` from a ViVi/Metrolist
  `.backup` zip, plays only (never its settings, which hold a YouTube cookie). Event times are
  local clock time stored as UTC. Merged with `ListeningStats.mergeAll(ADD)`; the newest imported
  play is kept in `files/listening_imports.json` (and in Sonder backups) so a re-import adds
  nothing. All restores now merge (`MergeMode.MAX` for our own backups) instead of replacing.
- **Automix from BitChord v1.9:** CrossfadeController, TrackAnalyzer, TransitionPlanner/Policy,
  LoopMix (Kotlin + `native/loopmix`, Signalsmith Stretch, `bitchord_loopmix` in CMake), the new
  Beat This! model (`beat_this_final0_q8.onnx`; the int8 one was retired upstream as broken) and
  the loop-mix splice in `PrecisionAudioSink`. The bit-perfect check in the controller was
  dropped (no bit-perfect output here). `AppSettings.smartMixView/automixDetail` are published
  but no Sonder screen shows them yet. If `libbitchord_loopmix.so` fails to load, Automix falls
  back to its blends.
- **Not compiled:** this round was committed without a build (no Android SDK in the session,
  and the owner asked for no build). Build and run the tests before shipping.

### 5.13 Round 1.9.1 (owner's bug list)
- **Queue:** played user-queued songs stay (Earlier); `consumePlayedUserQueue` is no longer
  called. Search inside Liked songs/playlists queues the full list. `GlowState.toggleIfCurrent`
  makes tapping the playing song pause/resume (in `playList`, `playSingle`, `playOrdered`).
- **Marks:** `SongMarks` (liked heart + `DownloadedMark`) is drawn by every `SongRow`, Home song
  cards, queue rows and artist top songs; `LocalShowDownloadedMark` turns the arrow off on
  Downloads. A fully downloaded collection shows only its cover badge.
- **Artists:** `GlowState.creditedArtists` / `openArtistRef`, `ArtistLinks` (one link per
  artist) in the player and album page, one "Go to …" per artist in the song menu.
  `FitWordsText` shrinks a display title only as much as its longest word needs.
- **Album page:** `AlbumHero` (cover full bleed, tint from it, Archivo title, actions) on
  `ReleaseBackground`; playlists keep the glow page.
- **Library ⋯:** `CollectionMenuSheet` for playlists, albums and artists (play next, queue,
  save to playlist, download/remove, pin, share, remove from library, unfollow);
  `GlowState.withSongsOf` reads a collection's songs (offline: downloaded ones).
- **Automix:** analysis requests reach one track further ahead (`requestAnalysisAround`); the
  owner's log showed 35 of 77 transitions planned with the incoming track still unanalysed
  (analysis took ~2-3 min per track on the phone with BALANCED = 2 threads).
- **Liquid background:** the readability shade and the player's underlay are neutral
  black/white, not the app's blue-teal base; artwork identity keys the cross-fade
  (`LiquidCovers.identity`) so size variants of one cover don't re-fade.
- **Logs:** three sessions (`older-session.log`), `AppLog.state` lines (network, foreground,
  memory, settings), route ids in navigation lines. `Connectivity` is the app-wide online state;
  `OfflinePill` shows above the mini player off Home. `CoilBitmapLoader` gives the notification
  cached artwork offline.
- **Test environment:** YouTube gives this cloud server no album data and cut-down artist pages;
  `ReviewScreenshotTest.realAlbumPage` injects a page instead.

### 5.14 Android TV (32-bit) and D-pad

- 32-bit: `armeabi-v7a` was already in the ABI splits and every native library (ffmpeg, ONNX
  Runtime, QuickJS, loopmix/analysis/dsd/dst) builds for it; the TV box takes
  `Sonder-<ver>-armeabi-v7a.apk` (or the universal one).
- Manifest: `LEANBACK_LAUNCHER` filter on MainActivity, `android:banner` (`drawable-xhdpi/tv_banner.png`),
  touchscreen/leanback/microphone/bluetooth `uses-feature` all `required="false"`.
- `ui/glow/TvFocus.kt`: `glowRipple()` (ripple + focus ring) is the app-wide `LocalIndication`
  and replaces every explicit `ripple()`; `FocusRing` replaces `indication = null`, so every
  clickable shows where the remote is. `Modifier.dpadAdjust` makes the seek bar (±10 s),
  volume bar (±5 %), EQ faders (±0.5 dB) and the playlist editor's drag handles (up/down move)
  work with arrows. `Modifier.focusBlocked` keeps focus out of pages/rail/mini player while the
  player, devices sheet or sign-in is on top; GlowApp clears focus when an overlay opens/closes
  or the page changes, so the next arrow starts on the new screen.
- Test: `TvDpadTest` drives the real UI at 960×540dp TV qualifiers with key events only.
- CI: `.github/workflows/build-apk.yml` builds all APKs on GitHub (signed when the
  `KEYSTORE_BASE64`/`KEYSTORE_PASSWORD`/`KEY_ALIAS`/`KEY_PASSWORD` secrets exist).

## 10. Project history (one commit per round, newest last)

| Commit | Round |
|---|---|
| `4bb5a47` | Cover Glow UI on BitChord |
| `11b681b`, `3608c4b` | settings navigation, screenshot harness, tablet layout, launcher icon |
| `f490e58`, `45da3da`, `6f0ffb2` | Metrolist lyrics engine and animations; translation; settings pages; polish |
| `3f00c8d` | liquid background (v1), colours, cover shadows, HD thumbnails, playing marks |
| `13e42c3` | lyrics menu, NetEase, word-sync fixes |
| `1df9811` | library: liked count, multi-select, remove from playlist, snapshot, sync |
| `6c67691` | queue: whole playlist, shuffle, remove |
| `8b900cf` | rename to Sonder, new icon, artist page redesign, volume control |
| `5d13adf`, `8b4dc4d` | home loads once, queue fixes, colour-accurate mesh, lighter startup |
| `1df68cd` … `b50ad14` | player spacing; liquid background from the cover; menu colours; download badges; lyrics cache; shadow and pane-switch fixes |
| `6c395a6` | bug sweep and optimisation (lazy lists, duplicate keys, lyrics per-frame cost, image sizes) |
| `251da24` | network: pings, eviction, session-scope backoff |
| `9d91106` | in-app logs and crash reports |
| `1ff5dbe` | mini-player swipe crash (NaN corners); launch: session wait, mood artwork requests |
| `f917729` | first version of this handoff |
| `d576392` | Metrolist lyrics parsing and fetching, lyrics search; playlist header, sorting, pins, liked hearts; Listen together page; dark-cover glow; light mode; download/offline/quality fixes |
| `bf6007b` | kept this version over Codebuff's `b5aa563`/`ccef359` (merge, strategy `ours`) |
| `6dc1972` | launch crash from Codebuff's string-set pins |
| `cec3d87` | download quality on the Audio quality page |
| `3c8a475` | lyrics follow the source order; parallel lookup; order-aware cache |
| `c57ec13` … `e1c7819` | word-by-word lyrics: word ends, live position, `LyricsClock`, scroll lead, no frame drops |

`git log` has the full detail; the commit messages explain causes as well as changes.

---

## 11. Gotchas checklist
- Size-relative maths in `graphicsLayer`/`drawWithCache`: use `fractionOf()`. Containers can be 0
  tall during exit animations.
- Never key a `LazyColumn` with raw remote IDs alone; dedupe or include the index.
- Don't put a whole list inside one `item {}`.
- Fading something with a shadow: use `ModulateAlpha` and make sure no ancestor layer clips at the
  shadow's edge (`AnimatedContent` does during transitions).
- Don't pass the playback position (which changes every frame) as a parameter to many composables;
  pass a reader lambda.
- `PlaybackService` shares the UI process: a crash there closes the app.
- Anything new that sends signed-in requests goes through `ensureSessionScope()`. Keep it
  non-blocking.
- New full-screen routes go in `chromeHidden`.
- The signing key must stay the same between builds the owner installs.
- Lyrics must reach the renderer through `toMetrolistText()` → `MetrolistLyrics.parseLyrics`; keep
  the gap markers, or word ends are lost again.
- Settings stored by an older or other build can have another type under the same key. Read new
  keys defensively (`runCatching`, or `prefs.all[key]`); a `ClassCastException` in `GlowPrefs.init`
  runs on every launch.
- Don't do many `TextMeasurer.measure` calls in one frame; spread them out.

### 5.15 Round 1.9.2 (image cache, thumbnails, TV performance, BitChord v1.9.1)
- **Engine:** BitChord's non-UI changes up to v1.9.1 merged (three-way, from `fea57eba`; upstream
  clone at `github.com/kushagrasinghx/BitChord`). Kept Sonder's side where they differ: logcat on
  in release (upstream strips `android.util.Log` with R8, which would empty Settings → Logs),
  hearts not stars, prefer-audio-version on, order-aware lyrics cache. Not taken: upstream UI,
  `AppNavigator`, `VideoThumbnails`, alternate launcher icons, SF Symbols. "Open with" on an audio
  file plays it (`LinkRequest.LocalFile` in `GlowApp`). **Committed without a local build**: the
  owner asked for builds on GitHub, and Actions was not starting jobs at the time.
- **Image cache limit:** Settings → Storage → Image cache limit (`GlowPrefs.imageCacheMb`,
  50 MB–2 GB). Coil sizes the disk cache when the loader is built, so it applies on next launch;
  `GlowPrefs.storedImageCacheBytes` reads it before the UI prefs are loaded.
- **Video thumbnails:** every size tries maxres → hq720 → sd → hq (rows used 320×180 `mqdefault`,
  the "sometimes sharp, sometimes soft" report). `VideoSquareCrop` (Coil `Transformation`, in
  `GlowArt.kt`) finds paired near-black bars (top+bottom, left+right) and takes the largest centred
  square inside the picture, so 4:3 frames lose their letterbox and 16:9 frames lose only their
  sides. Used by `ArtImage`, palettes, the liquid background and the notification artwork.
  `ArtImage(square = false)` for wide cards (Home's featured card).
- **Performance** (`data/PerformanceProfile.kt`, Settings → Performance): one switch each for the
  moving player background, cover shadows, image fade-in, animations, HD thumbnails, word-by-word
  lyrics, audio analysis, low-memory mode and the diagnostic log. On a TV or a low-RAM device the
  heavy ones default off; "Use TV settings" / "Turn all on". The owner's TV: 32-bit, Android 13,
  **1 GB RAM** (so `LowRam` is on there too). Low-memory: 10% memory cache, two decodes at a time.
- **Remote:** the Menu key opens the song menu on song rows, Home cards and artist top songs
  (`Modifier.menuKey` in `TvFocus.kt`).
- Tip for a sideloaded TV install: `adb shell cmd package compile -m speed-profile -f com.coverglow.music`
  compiles the baseline profile at once instead of waiting for the idle-time dexopt.

### 5.16 Round 1.9.3–1.9.5
- **Field-log tools:** `MainThreadWatchdog` (in `data/AppLog.kt`) logs the main thread's stack
  (tag `SonderStall`, up to six samples per stall) whenever it is stuck ≥700 ms. Startup logs
  each `Application.onCreate` step ≥15 ms and the time to first frame (`startup: …`).
- **Fixed from the owner's logs:** YouTube history (signature timestamp falls back to the
  music.youtube.com shell / player script, `Innertube.signatureTimestampFallback`); song-start
  freezes in autoplay (`QueueBuilder.RecordingIndex` instead of pairwise regex comparisons).
- **Wide/TV player** (`WidePlayer` in `PlayerScreen.kt`, any width ≥840dp in landscape): rail,
  player, Lyrics / Up next / Devices tabs top-right; no tab = player centred; ⋯ by the tabs opens
  the lyrics menu. Phone landscape has the lyrics menu in its header.
- **Lyrics blur** (`PerformanceProfile.lyricsBlur`, Settings → Performance → Blur other lines).
- **Download songs you like** (`GlowPrefs.downloadLiked`, Settings → Storage).
- **Remote and text boxes:** `rememberRemoteTextGate()` (TvFocus.kt) on `SearchField` and
  `GlowTextField`: with a remote, the box takes focus and OK opens the keyboard.
- **Widget:** the 4×2 widget is Sonder's card (`MediaWidgetArt.sonderCard`, cover-tinted).
- **Up next** follows the current song (shuffle used to leave it at the top).

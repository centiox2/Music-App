# Sonder

Sonder is the Cover Glow interface running on Metrolist. This branch
(`claude/metrolist-backend`) is a fork of Metrolist `main`, so upstream merges
stay possible. Everything Sonder adds lives in `androidApp/src/sonder/kotlin`.
The rest of the tree is Metrolist, with only the changes listed below.

## Layout

- `com.sonder.ui.glow`: the Cover Glow screens (Home, Search, Library, Player, lyrics, sheets, settings).
- `com.sonder.backend`: adapters that give the Glow screens the data model and verbs they were written against, carried out by Metrolist:
  - `MainViewModel` handles home, search, library, detail pages, likes and lyrics, using `GlobalYouTube.repository`, `SongLikeState` and `LyricsRepository`.
  - `playback/Playback.kt` drives `PlayerConnection` (queue, radio, transport, repeat) and starts downloads through `SongDownloadManager`.
  - `download/Downloads.kt` reads downloaded songs from Metrolist's database. Album and playlist "downloaded" markers are Sonder's own record.
  - `settings/AppSettings.kt` reads and writes Metrolist's `Settings.shared` wherever Metrolist has the setting.
- `SonderRoot` is the app root. It restores the session, applies the content region, provides the player connection and Listen Together manager, and routes incoming links. `MainActivity` shows it in place of `MetrolistApp`, after Metrolist's own onboarding.

## Screens built on Metrolist

- Settings: the Cover Glow look settings come first. The rest is Metrolist's settings registry drawn in Glow style (`MetroSettings.kt`). Storage, backup, equalizer, about and integrations are Glow pages over Metrolist's managers (`GlowSettingsPages.kt`). Registry rows that Metrolist draws by hand, and pages built from them, are left out.
- Sign-in: `GlowLogin.kt` is Metrolist's WebView sign-in with Glow bars, sheets and buttons.
- Onboarding: Metrolist's onboarding is skipped (marked done with crash reports and update checks off). The Cover Glow onboarding runs instead.
- Crash screen: `CrashActivity` shows `SonderCrashScreen`, with no update prompt.
- Devices: casting uses Metrolist's cast devices (Chromecast, DLNA, Sonos, FCast).
- Listen Together: runs on `AndroidListenTogetherManager`. Room codes have 8 characters. `metrolist://listen-together/…` and metrolist.cc invite links open the join page.
- Lyrics menu: provider choice, search and edits go through Metrolist's lyrics providers.

## Changes to Metrolist's own files

- `settings.gradle.kts` and the build: desktop and iOS are removed. Application id `com.coverglow.music`, label "Sonder", updater off.
- Release builds use the no-op Sentry and playback error reporters, so nothing is sent to Metrolist's crash reporting.
- `androidApp/build.gradle.kts` adds `src/sonder/kotlin` and the Material icons library.
- `MainActivity` shows `SonderRoot` and skips Metrolist's onboarding.
- `CrashActivity` shows the Glow crash screen.

## Not carried over from BitChord

JioSaavn and add-on sources, SMB/WebDAV, bit-perfect USB/DSD, automix/LoopMix, the Wear OS app, Apple/Spotify canvas and listening statistics.

## Building

`.github/workflows/build-apk.yml` builds a debug APK (artifact `sonder-debug`) on every push to this branch. A manual run builds a signed release. The release is published to phone-latest/tv-latest only when `publish` is ticked.

# Lyrics timing: device test plan

Hand this file to a Claude Code session running **on the computer with the Android SDK**, with
a phone (or emulator) attached over `adb`. The goal is to measure whether synced lyrics are
**late**, **jump**, or **stutter**, using real numbers rather than eyeballing.

## Background (what to know before testing)

- App: **Sonder** (repo `centiox2/Music-App`, branch `claude/serene-ptolemy-yoa9t4`).
  Package: `com.coverglow.music` (release) / `com.coverglow.music.dev` (dev debug build).
- Lyrics, the seek bar and the lyrics-timing screen all read one smoothed clock,
  `app/src/main/java/com/music/bitchord/ui/glow/PlayheadClock.kt`, fed by
  `GlowState.playheadMs()` (`app/src/main/java/com/music/bitchord/ui/glow/GlowState.kt`), which
  reads the service's ExoPlayer position directly (`playback/LivePosition.kt`).
- How the clock behaves:
  - Runs at playback speed, steering its **rate** ±8 % toward the player (smooths wobble).
  - Lag > 120 ms lasting 250 ms → "catch-up": runs up to 25 % fast until within 25 ms.
  - Player > 700 ms ahead → jumps forward. Player behind by 700 ms–3 s → waits. ≥ 3 s → re-anchors.
  - Only goes backwards on a real seek (the player's discontinuity counter).
- History of user reports: first **stutter** (fixed by rate steering), then **lyrics late**
  (fixed by catch-up, first as a snap), then **"it jumps a little"** (the snap; replaced by the
  25 % fast catch-up in commit `b00e91ae`). This test checks the latest build.

## 1. Get the build

Either the APK the user provides, or the latest CI build:

- Phone (arm64): https://github.com/centiox2/Music-App/releases/download/phone-latest/Sonder-Phone.apk
  (check the release notes say `@ b00e91a` or later — the trace logging below needs the commit
  after `b00e91ae`), or
- Build locally: `./gradlew :app:assembleDevDebug` → `app/build/outputs/apk/dev/debug/`.

```bash
adb devices
```

```bash
adb install -r Sonder-Phone.apk
```

## 2. Turn on the playhead trace

The app logs one line per frame from the lyrics clock when this property is set (it checks
once a second, no restart needed):

```bash
adb shell setprop log.tag.SonderPlayhead VERBOSE
```

Each line: `t=<ms> reading=<player ms> shown=<lyrics ms> diff=<reading-shown> catch=<0|1> play=<0|1>`

- `reading` = what ExoPlayer reports; `shown` = what the lyrics/seek bar display.
- `diff` > 0 means the lyrics are **behind** the music.

Turn it off afterwards with `adb shell setprop log.tag.SonderPlayhead ""`.

## 3. Scenarios to record

For each, clear the log, do the steps with the **player screen open on the lyrics** (the clock
only runs while something reads it), then save the log:

```bash
adb logcat -c
```

```bash
adb logcat -v raw -s SonderPlayhead:V > scenario-N.log
```

(Stop with Ctrl+C after ~30–60 s.)

1. **Steady play, phone speaker** — a song with word-synced lyrics, 60 s, no touching.
2. **Steady play, Bluetooth headphones** — same, 60 s.
3. **Start of a song** — skip to a new track, record its first 20 s (speaker and Bluetooth).
4. **Pause/resume** — pause 3 s, resume; repeat 5 times (speaker and Bluetooth).
5. **Seek** — tap the seek bar forward and back a few times.
6. **Bit-perfect / USB DAC** (only if available) — steady play 60 s.
7. **Busy app** — scroll the lyrics or open/close the queue while playing.

Optionally also record the screen for a visual check:

```bash
adb shell screenrecord --time-limit 30 /sdcard/lyrics.mp4
```

```bash
adb pull /sdcard/lyrics.mp4
```

## 4. What to compute from each log

Write a small script (Python is fine) over the `t`, `reading`, `shown`, `diff`, `catch` fields,
using only lines with `play=1`:

- **Lateness**: median and 95th percentile of `diff`. Target: median within ±30 ms, p95 < 80 ms
  in steady play. A consistently positive median = lyrics late.
- **Jumps**: per-frame `shown` step vs. elapsed `t`. Rate = Δshown / Δt. Flag any frame where
  rate > 1.3 or a step > 40 ms beyond real time (a visible jump), and any `shown` going backwards
  without a seek.
- **Stutter**: frames where `shown` doesn't advance while playing (rate ≈ 0), and the spread of
  the rate (std dev). Target: rate stays in ~0.9–1.1 outside catch-up, ≤ 1.25 during catch-up.
- **Catch-up frequency**: how often `catch` flips to 1 in steady play and how long each lasts.
  Frequent catch-ups in steady play mean the player's reading has a step or drift pattern the
  clock should handle differently.
- **Reading pattern**: how `reading` itself moves — step size and interval (e.g. jumps every
  20 ms / 100 ms / irregular), any backward steps, and the offset after start/resume. This is the
  key input for tuning the clock.
- **Frame timing**: gaps in `t` > 50 ms (dropped frames / busy main thread).

## 5. Report back

For each scenario: device model, Android version, output (speaker / Bluetooth codec / USB), the
numbers above, and a short excerpt (~50 lines) of the log around any jump or lateness found.
Also note anything seen by eye (late words, jumps, stutters) with the time it happened.

If a problem is confirmed, the fix belongs in `PlayheadClock.kt` (its constants: `CATCH_UP_MS`,
`CATCH_UP_AFTER_NANOS`, `CATCH_UP_CORRECTION`, `CATCH_UP_TIME_CONSTANT_MS`, `CAUGHT_UP_MS`,
`MAX_CORRECTION`, `TIME_CONSTANT_MS`, `JUMP_MS`). Its unit tests are in
`app/src/test/java/com/music/bitchord/ui/glow/PlayheadClockTest.kt`: add one replaying the
recorded `reading` values from the log as a regression test before changing the clock, run with
`./gradlew :app:testDevDebugUnitTest --tests '*PlayheadClockTest'`.

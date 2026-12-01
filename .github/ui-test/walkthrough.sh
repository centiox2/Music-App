#!/usr/bin/env bash
# Drives Sonder on the CI emulator and saves what it saw: screenshots, UI dumps,
# frame timings (gfxinfo) and the app's logcat, all under $OUT.
set -u
OUT=${OUT:-ui-test-out}
APK=${1:?apk path}
mkdir -p "$OUT"
n=0

shot() { n=$((n + 1)); adb exec-out screencap -p > "$OUT/$(printf %02d $n)-$1.png"; echo "shot $n $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1; adb shell cat /sdcard/ui.xml; }

# Taps the first node whose text or content-desc equals $1 (or contains it with -c).
tap() {
  local mode=eq; [ "$1" = -c ] && { mode=contains; shift; }
  local xml node b
  for _ in 1 2 3 4 5; do
    xml=$(dump)
    if [ $mode = eq ]; then
      node=$(echo "$xml" | grep -oE "<node [^>]*(text|content-desc)=\"$1\"[^>]*>" | head -1)
    else
      node=$(echo "$xml" | grep -oE "<node [^>]*(text|content-desc)=\"[^\"]*$1[^\"]*\"[^>]*>" | head -1)
    fi
    if [ -n "$node" ]; then
      b=$(echo "$node" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | grep -oE '[0-9]+')
      set -- $b
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 ))
      echo "tapped '$*'"
      return 0
    fi
    sleep 2
  done
  echo "NOT FOUND: $1"
  echo "$xml" > "$OUT/notfound-$(date +%s).xml"
  return 1
}

frames() { adb shell dumpsys gfxinfo $PKG > "$OUT/gfx-$1.txt"; grep -E "Total frames|Janky|percentile" "$OUT/gfx-$1.txt" | sed "s/^/[$1] /"; adb shell dumpsys gfxinfo $PKG reset > /dev/null; }

adb install -r "$APK"
# Debug builds carry a .debug suffix.
PKG=$(adb shell pm list packages | grep -o "com.coverglow.music[.a-z]*" | head -1)
echo "package $PKG"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb logcat -c
adb shell settings put global window_animation_scale 1
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 25
shot launch
dump > "$OUT/launch.xml"

tap "Continue without an account" && sleep 3
shot onboarding
# The Cover Glow onboarding (notifications, then the rest): skip it.
tap Skip && sleep 3
tap "Not now" && sleep 3
adb shell dumpsys gfxinfo $PKG reset > /dev/null
sleep 20
shot home
dump > "$OUT/home.xml"
for _ in 1 2 3 4 5 6; do adb shell input swipe 540 1800 540 600 300; sleep 1; done
shot home-scrolled
for _ in 1 2 3 4 5 6; do adb shell input swipe 540 600 540 1800 300; sleep 1; done
frames home-scroll

tap Search && sleep 4
shot search
frames search

# Start a known song through a shared link, the same way a user would.
adb shell am start -a android.intent.action.VIEW -d "https://music.youtube.com/watch?v=4NRXx6U8ABQ" -p $PKG > /dev/null
sleep 20
shot after-link
dump > "$OUT/after-link.xml"
tap -c "Blinding Lights" && sleep 4
shot player
dump > "$OUT/player.xml"
frames player-open

tap Lyrics && sleep 2
adb shell dumpsys gfxinfo $PKG reset > /dev/null
for i in 1 2 3 4 5 6 7 8; do sleep 3; shot "lyrics-$i"; done
dump > "$OUT/lyrics.xml"
frames lyrics-playing

# Seek forward and back: lyrics should follow.
adb shell input keyevent KEYCODE_MEDIA_FAST_FORWARD
sleep 3
shot lyrics-after-ff
tap "Lyrics options" && sleep 2 && shot lyrics-menu
adb shell input keyevent KEYCODE_BACK
sleep 2

adb shell input keyevent KEYCODE_BACK
sleep 3
shot back-home
frames end

adb shell dumpsys meminfo $PKG > "$OUT/meminfo.txt"
pid=$(adb shell pidof $PKG | tr -d '\r')
adb logcat -d > "$OUT/logcat-all.txt"
[ -n "$pid" ] && adb logcat -d --pid="$pid" > "$OUT/logcat-app.txt"
grep -E "Skipped [0-9]+ frames|Davey|FATAL|AndroidRuntime" "$OUT/logcat-all.txt" | head -50 > "$OUT/jank-and-crashes.txt"
cat "$OUT/jank-and-crashes.txt"
exit 0

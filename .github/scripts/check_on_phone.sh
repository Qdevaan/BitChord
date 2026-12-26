#!/usr/bin/env bash
# Opens the app on an emulated phone and measures how long it takes. Fails if it crashes or freezes, or if it got much
# slower than the previous version.
#
# Usage: check_on_phone.sh <apk> [apk of the previous version]
# PART says what to do: "speed" measures, "pages" opens every page and saves a picture of it, "videos" does so for the
# pages about YouTube's videos.
# Writes screenshots, logs and results.md to $OUT (default: phone).
set -euo pipefail

apk="$1"
previous="${2:-}"
[ -f "$previous" ] || previous=
OUT="${OUT:-phone}"
RUNS="${RUNS:-5}"
PART="${PART:-speed}"
PKG=com.bitchord.personal
ACTIVITY="$PKG/com.music.bitchord.MainActivity"
DATA="/data/data/$PKG"
IMAGE='system-images;android-34;google_apis;x86_64'
# Without this, avdmanager may save the phone where the emulator doesn't look for it
export ANDROID_AVD_HOME="$HOME/.android/avd"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

work=$(mktemp -d)
mkdir -p "$OUT" "$ANDROID_AVD_HOME"
failed=0

start_phone() {
  echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules > /dev/null
  sudo udevadm control --reload-rules
  sudo udevadm trigger --name-match=kvm
  (yes || true) | sdkmanager --install emulator platform-tools "$IMAGE" > /dev/null
  echo no | avdmanager create avd --force -n phone -k "$IMAGE" -d pixel_7 > /dev/null
  emulator -avd phone -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 \
    -cores 4 > "$OUT/emulator.log" 2>&1 &
  local emulator_pid=$!
  sleep 5
  if ! kill -0 "$emulator_pid" 2> /dev/null; then
    cat "$OUT/emulator.log"
    return 1
  fi
  timeout 300 adb wait-for-device
  timeout 300 bash -c 'until [ "$(adb shell getprop sys.boot_completed | tr -d "\r")" = 1 ]; do sleep 2; done'
  adb root > /dev/null
  adb wait-for-device
  # Its own setup would use the processor during the first measurements
  sleep 20
}

run_on_phone() { adb shell "$1" | tr -d '\r'; }

# Skips the welcome screens
put_data() {
  local uid
  uid=$(run_on_phone "stat -c %u $DATA")
  cat > "$work/settings.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <boolean name="onboarding_complete" value="true" />
</map>
XML
  adb push "$work/settings.xml" /data/local/tmp/settings.xml > /dev/null
  run_on_phone "mkdir -p $DATA/shared_prefs && cp /data/local/tmp/settings.xml $DATA/shared_prefs/bitchord_settings.xml"
  run_on_phone "chown -R $uid:$uid $DATA/shared_prefs && restorecon -R $DATA"
  adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
  adb shell pm grant "$PKG" android.permission.READ_MEDIA_AUDIO || true
}

# Prints "<ms until the first screen> <longest time in ms that the screen was stuck>", the median of all the runs
measure() {
  local opened stuck
  adb shell cmd package compile -m speed-profile -f "$PKG" > /dev/null
  : > "$work/runs"
  for _ in $(seq "$RUNS"); do
    adb shell am force-stop "$PKG"
    sleep 2
    adb logcat -c || true
    opened=$(run_on_phone "timeout 60 am start -W -n $ACTIVITY" | sed -n 's/^TotalTime: //p')
    sleep 12
    adb logcat -d > "$work/log"
    # Each frame that was skipped is 1/60 of a second
    stuck=$(sed -n 's/.*Skipped \([0-9]*\) frames.*/\1/p' "$work/log" | sort -n | tail -1)
    echo "${opened:-60000} $((${stuck:-0} * 1000 / 60))" | tee -a "$work/runs" >&2
    cat "$work/log" >> "$OUT/$1.log"
  done
  echo "$(cut -d' ' -f1 "$work/runs" | sort -n | sed -n "$(((RUNS + 1) / 2))p") $(cut -d' ' -f2 "$work/runs" |
    sort -n | sed -n "$(((RUNS + 1) / 2))p")"
}

# Prints how long 9 out of 10 frames take at most, in ms, while the first screen scrolls. The median of three times.
measure_scrolling() {
  local frame
  # Compiled completely, because an update starts without what Android learned about the version before it
  adb shell cmd package compile -m speed -f "$PKG" > /dev/null
  : > "$work/frames"
  for _ in 1 2 3; do
    adb shell am force-stop "$PKG"
    adb shell am start -W -n "$ACTIVITY" > /dev/null
    sleep 12
    adb shell dumpsys gfxinfo "$PKG" reset > /dev/null
    for _ in 1 2 3 4; do
      adb shell input swipe 540 1700 540 700 200
      sleep 0.5
    done
    for _ in 1 2 3 4; do
      adb shell input swipe 540 700 540 1700 200
      sleep 0.5
    done
    frame=$(run_on_phone "dumpsys gfxinfo $PKG" | sed -n 's/^90th percentile: \([0-9]*\)ms$/\1/p' | head -1)
    echo "${frame:-0}" | tee -a "$work/frames" >&2
  done
  sort -n "$work/frames" | sed -n 2p
}

SONG=file:///sdcard/Music/tone.wav
# A quiet tone of four minutes, so playing doesn't depend on the internet
make_song() {
  python3 - "$work/tone.wav" <<'PY'
import array, math, sys, wave
rate = 44100
second = array.array('h')
for i in range(rate):
    value = int(3000 * math.sin(2 * math.pi * 220 * i / rate))
    second.extend((value, value))
with wave.open(sys.argv[1], 'wb') as song:
    song.setnchannels(2)
    song.setsampwidth(2)
    song.setframerate(rate)
    for _ in range(240):
        song.writeframes(second.tobytes())
PY
  local i id
  for i in 1 2 3 4 5; do
    adb push "$work/tone.wav" /sdcard/Music/tone.wav > /dev/null || true
    adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1 || true
    sleep 3
    id=$(run_on_phone 'content query --uri content://media/external/audio/media --projection _id:_display_name' |
      sed -n 's/.*_id=\([0-9]*\), _display_name=tone.wav.*/\1/p' | tail -1)
    if [ -n "$id" ]; then
      SONG="content://media/external/audio/media/$id"
      return
    fi
  done
  run_on_phone 'ls -l /sdcard/Music' > "$OUT/no-song.txt" || true
}

processor_time() {
  # In hundredths of a second, all threads together
  run_on_phone "cat /proc/\$(pidof $PKG)/stat" | sed 's/.*) //' | awk '{print $12 + $13}'
}

# Prints how many ms of processor time a minute of playing takes with the screen off, or "-" if nothing plays
measure_playing() {
  local before after
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACTIVITY" > /dev/null
  sleep 8
  adb shell pm grant "$PKG" android.permission.READ_MEDIA_AUDIO || true
  adb shell am start -a android.intent.action.VIEW -d "$SONG" -t audio/x-wav -n "$ACTIVITY" > /dev/null
  # Read whole before searching: a grep that stops early would make the reading fail
  for _ in 1 2 3 4 5 6; do
    sleep 5
    run_on_phone 'dumpsys media_session' > "$work/sessions"
    grep -qE 'state=(PLAYING\(3\)|3),' "$work/sessions" && break
  done
  if ! grep -qE 'state=(PLAYING\(3\)|3),' "$work/sessions"; then
    adb exec-out screencap -p > "$OUT/not-playing.png"
    cp "$work/sessions" "$OUT/not-playing.txt"
    echo '-'
    return
  fi
  adb shell input keyevent SLEEP
  sleep 20
  before=$(processor_time)
  sleep 60
  after=$(processor_time)
  adb shell input keyevent WAKEUP
  adb shell wm dismiss-keyguard
  sleep 2
  echo $(((after - before) * 10))
}

count_failures() {
  grep -cE "ANR in $PKG|Process: $PKG[, ]" "$OUT/$1.log" || true
}

# Taps what has this text or description, or holds it for so many ms. Of several, the last one, or the first with WHICH=head.
tap_text() {
  local bounds hold="${2:-}"
  adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1 || return 1
  bounds=$(run_on_phone 'cat /data/local/tmp/ui.xml' | grep -oE "(text|content-desc)=\"$1\"[^>]*bounds=\"[^\"]*\"" | "${WHICH:-tail}" -n 1 |
    grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | tr '[],' '   ')
  [ -n "$bounds" ] || return 1
  # shellcheck disable=SC2086
  set -- $bounds
  local x=$((($1 + $3) / 2)) y=$((($2 + $4) / 2))
  if [ -n "$hold" ]; then adb shell input swipe "$x" "$y" "$x" "$y" "$hold"; else adb shell input tap "$x" "$y"; fi
}

# Waits up to 45 seconds until the app plays, in its own player or on YouTube's page. Says which.
plays() {
  local state
  for _ in 1 2 3 4 5 6 7 8 9; do
    sleep 5
    state=$(run_on_phone 'dumpsys media_session' | grep -A 12 "package=$PKG" | grep -oE 'state=[A-Z]+\([0-9]\), position=[0-9]+' | head -1 || true)
    if grep -qE 'PLAYING\(3\), position=[1-9]' <<< "$state"; then
      echo "- $1: plays" | tee -a "$OUT/plays.md"
      return
    fi
    # What the page plays is no session of the app's, but its sound is
    if ! grep -qE 'PLAYING|BUFFERING' <<< "$state" && run_on_phone 'dumpsys audio' | grep -E "u/pid:$uid/" | grep -q 'state:started'; then
      echo "- $1: plays on YouTube's page" | tee -a "$OUT/plays.md"
      return
    fi
  done
  echo "- $1: does not play (${state:-no player})" | tee -a "$OUT/plays.md"
  return 1
}

# Whether the page on screen is YouTube asking for a sign-in instead of playing
turned_away() {
  adb shell rm -f /data/local/tmp/ui.xml
  adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1 || true
  run_on_phone 'cat /data/local/tmp/ui.xml 2>/dev/null' | grep -qiE 'not a bot'
}
# Pauses first, so what played before isn't taken for it
open_video() { adb shell input keyevent MEDIA_PAUSE; adb shell am start -a android.intent.action.VIEW -d "https://$1/watch?v=$2" -n "$ACTIVITY" > /dev/null; }

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

# Fails if the page that is open lacks this text, or shows a server's answer as it came
expect() {
  local page tries
  for tries in 1 2 3; do
    adb shell rm -f /data/local/tmp/ui.xml
    adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1 || true
    page=$(run_on_phone 'cat /data/local/tmp/ui.xml 2>/dev/null' || true)
    if grep -qE 'Client request|INVALID_ARGUMENT' <<< "$page"; then break; fi
    if grep -qE "(text|content-desc)=\"[^\"]*($2)" <<< "$page"; then return; fi
    sleep 3
  done
  echo "$1: no \"$2\" there" | tee -a "$OUT/wrong-pages.txt"
}

open_page() { adb shell am start -a com.music.bitchord.personal.SHORTCUT --es does PAGE --es id "$1" -n "$ACTIVITY" > /dev/null; }
back() { adb shell input keyevent BACK; sleep 2; }

take_screenshots() {
  local screen row
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACTIVITY" > /dev/null
  sleep 15
  shot 0-start
  expect Home 'Keep listening|Playing now'
  adb shell input swipe 540 1900 540 700 300
  sleep 2
  shot home-scrolled
  for _ in 1 2 3 4 5; do adb shell input swipe 540 1900 540 500 200; done
  sleep 2
  shot home-end
  tap_text Search && sleep 6
  shot Search
  expect Search 'Songs, artists, videos'
  if tap_text 'Songs, artists, videos'; then
    sleep 4
    shot Search-field
    # The first takes the keyboard away
    back
    tap_text Search || back
    sleep 1
  fi
  if tap_text 'Mixes for you'; then
    sleep 5
    shot Mixes-for-you
    back
  fi
  tap_text Library && sleep 6
  shot Library
  # By their rows, as a finger opens them
  while IFS='|' read -r -u 3 screen row; do
    if tap_text "$screen"; then
      sleep 5
      shot "Library-${screen// /-}"
      expect "$screen" "$row"
      if [ "$screen" = 'All songs' ]; then
        # Not the small player's, which is the last one
        WHICH=head tap_text tone 900 || true
        sleep 2
        shot song-menu
        if tap_text More; then
          sleep 2
          shot song-menu-more
        fi
        back
      fi
      expect_library
    else
      echo "Library: no row $screen" | tee -a "$OUT/wrong-pages.txt"
    fi
  done 3<<< $'All songs|Find a song\nSmart playlists|On repeat\nLocal music|tone\nDownloads|Downloads'
  tap_text Home && sleep 2
  tap_text You && sleep 5
  shot You
  expect You 'Settings'
  if tap_text More; then
    sleep 2
    adb shell input swipe 540 1700 540 900 300
    sleep 2
    shot You-more
    tap_text Less || true
    sleep 2
  fi
  tap_text Settings && sleep 5
  shot Settings
  adb shell input swipe 540 1900 540 700 300
  sleep 2
  shot Settings-scrolled
  back
  # A real song, from the link that YouTube Music shares. Whether it plays depends on YouTube letting this computer in.
  adb shell am start -a android.intent.action.VIEW -d 'https://music.youtube.com/watch?v=dQw4w9WgXcQ' -n "$ACTIVITY" > /dev/null
  sleep 20
  shot song
  tap_text Home || true
  sleep 3
  shot Home-playing
  # Home is where it was left, so back up to its head
  adb shell input swipe 540 700 540 1900 200
  adb shell input swipe 540 700 540 1900 200
  sleep 2
  # The texts can't be read while a video moves in the small player, so that is tapped by its place then
  tap_text '(Playing now|Keep listening)' || adb shell input tap 450 2057
  sleep 5
  shot player
  adb shell input swipe 540 1500 540 500 300
  sleep 3
  shot player-swiped-up
  adb shell dumpsys media_session > "$OUT/media-session.txt" || true
  # The personal pages, by the way the app icon's shortcuts open them
  back
  for screen in MIX RELEASES TASTE KEEP IMPORT GOALS SOUND CURVES VISUALIZER DRIVE ALARM RELAX QUIZ; do
    open_page "$screen"
    sleep 5
    shot "page-$screen"
  done
  adb logcat -d > "$OUT/screens.log"
}

# Back to the Library, however many menus and keyboards are over it
expect_library() {
  local page
  for _ in 1 2 3; do
    back
    adb shell uiautomator dump /data/local/tmp/ui.xml > /dev/null 2>&1 || true
    page=$(run_on_phone 'cat /data/local/tmp/ui.xml' || true)
    if grep -q 'text="Smart playlists"' <<< "$page" && grep -q 'text="Local music"' <<< "$page"; then return; fi
  done
}

# Whether videos are found and play depends on YouTube letting this computer in, so what is on these pages is only
# looked at in the pictures; crashes count, and so does a page of YouTube's that plays nothing when the app itself does.
take_video_screenshots() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACTIVITY" > /dev/null
  sleep 10
  adb shell "am start -a com.music.bitchord.personal.SHORTCUT --es does VIDEOS --es id 'history of rome podcast' -n $ACTIVITY" > /dev/null
  sleep 10
  shot v-search
  adb shell input swipe 540 1800 540 600 300
  sleep 4
  shot v-search-scrolled
  open_page CHANNEL:UCsXVk37bltHxD1rDPwtNM8Q
  sleep 8
  if tap_text Follow; then sleep 2; fi
  shot v-channel
  open_page VIDEOS
  sleep 6
  shot v-page
  # A music video first: when not even that plays, YouTube doesn't let this computer in, and the app is not to blame
  local uid
  uid=$(run_on_phone "stat -c %u $DATA")
  open_video music.youtube.com dQw4w9WgXcQ
  if plays 'A music video'; then
    # YouTube's own page of it, which has to play what the app's player may
    adb shell input keyevent MEDIA_PAUSE
    adb shell am start -a com.music.bitchord.personal.SHORTCUT --es does SITE --es id dQw4w9WgXcQ -n "$ACTIVITY" > /dev/null
    if ! plays "The same on YouTube's page"; then
      if turned_away; then
        echo "  YouTube asks this computer to prove it is no robot, so its page could not be tried" | tee -a "$OUT/plays.md"
      else
        echo "YouTube's page: plays nothing" | tee -a "$OUT/wrong-pages.txt"
      fi
    fi
    shot v-site
    adb shell input keyevent HOME
    sleep 5
    shot v-window
    adb shell am start -n "$ACTIVITY" > /dev/null
    sleep 5
    shot v-back-in-the-app
    # The cross over the page. Its texts can't be read while the picture moves.
    adb shell input tap 58 168
    sleep 3
    shot v-site-closed
  fi
  for id in jNQXAC9IVRw aircAruvnKk HeQX2HjkcNo; do
    open_video www.youtube.com "$id"
    if plays "The video $id"; then
      shot "v-plays-$id"
    else
      # Then it is for YouTube to say why, on its own page
      shot "v-refused-$id"
      expect "The video $id" 'Played by YouTube'
    fi
  done
  shot v-player
  # Off YouTube's page, if that is where it plays
  adb shell input tap 58 168
  sleep 3
  # The texts can't be read while the picture moves
  adb shell input keyevent MEDIA_PAUSE
  sleep 2
  if tap_text Chapters; then
    sleep 4
    shot v-chapters
    back
  fi
  if tap_text Audio; then
    sleep 3
    shot v-audio
    tap_text Video || true
    sleep 2
  fi
  adb shell dumpsys media_session > "$OUT/media-session.txt" || true
  back
  tap_text Search || true
  sleep 5
  shot v-new-videos
  # Started again, a long video goes on where it was left
  sleep 11
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$ACTIVITY" > /dev/null
  sleep 8
  open_page VIDEOS
  sleep 6
  shot v-page-later
  adb logcat -d > "$OUT/screens.log"
}

start_phone
make_song

if [ "$PART" != speed ]; then
  # The app's own account of how each video was fetched
  adb shell setprop log.tag.BitChord DEBUG
  adb logcat -G 16M || true
  adb install "$apk" > /dev/null
  put_data
  # Something that was played before, as on a phone in use
  adb shell am start -W -n "$ACTIVITY" > /dev/null
  sleep 8
  adb shell am start -a android.intent.action.VIEW -d "$SONG" -t audio/x-wav -n "$ACTIVITY" > /dev/null
  sleep 10
  if [ "$PART" = videos ]; then take_video_screenshots; else take_screenshots; fi
  crashes=$(count_failures screens)
  echo "Crashes and freezes while opening every page: $crashes" | tee "$OUT/pages.md" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
  if [ "$crashes" -gt 0 ]; then
    echo "::error::The app crashed or froze on the emulated phone"
    grep -hE -A 25 "ANR in $PKG|FATAL EXCEPTION" "$OUT/screens.log" | head -80
    exit 1
  fi
  if [ -s "$OUT/wrong-pages.txt" ]; then
    echo "::error::A page didn't show what it is for"
    cat "$OUT/wrong-pages.txt"
    exit 1
  fi
  exit 0
fi

echo '| Version | Opens in | Longest freeze | Slowest frames when scrolling | Processor time per minute, screen off | Crashes and freezes |' > "$OUT/results.md"
echo '|---|---|---|---|---|---|' >> "$OUT/results.md"

adb install "${previous:-$apk}" > /dev/null
put_data
if [ -n "$previous" ]; then
  read -r old_opened old_stuck <<< "$(measure previous)"
  old_frame=$(measure_scrolling)
  old_playing=$(measure_playing)
  echo "| Previous | $old_opened ms | $old_stuck ms | $old_frame ms | $old_playing ms | $(count_failures previous) |" >> "$OUT/results.md"
  # Also checks that it installs as an update, with the data of the previous version
  adb install -r "$apk" > /dev/null
fi
read -r opened stuck <<< "$(measure new)"
frame=$(measure_scrolling)
playing=$(measure_playing)
# Scrolling and playing count too
adb logcat -d >> "$OUT/new.log"
crashes=$(count_failures new)
echo "| New | $opened ms | $stuck ms | $frame ms | $playing ms | $crashes |" >> "$OUT/results.md"
cat "$OUT/results.md" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"

if [ "$crashes" -gt 0 ]; then
  echo "::error::The app crashed or froze on the emulated phone"
  grep -hE -A 25 "ANR in $PKG|FATAL EXCEPTION" "$OUT/new.log" | head -80
  failed=1
fi
if [ -n "$previous" ] && [ $((opened + stuck)) -gt $(((old_opened + old_stuck) * 3 / 2 + 500)) ]; then
  echo "::error::The app opens much slower than the previous version"
  failed=1
fi
# The emulated phone draws without a graphics card, so only a big difference means something
if [ -n "$previous" ] && [ "$old_frame" -gt 0 ] && [ "$frame" -gt $((old_frame * 2 + 30)) ]; then
  echo "::error::Scrolling is much slower than in the previous version"
  failed=1
fi
exit "$failed"

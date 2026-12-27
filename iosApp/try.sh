#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the app on a simulator, opens its screens one after another and takes pictures of them (out/shots).
# Then the real thing: the desktop's side of the Wi-Fi link talks to the running iPhone app (LanPhoneTest).
set -uo pipefail
# (macOS has no `timeout`: a simulator that hangs must not take the whole build with it)
within() { perl -e 'alarm shift; exec @ARGV' "$@"; }
xc() { within 180 xcrun simctl "$@"; }
APP=${1:?path to Noderaft.app}
ID=io.github.qwukato.noderaft
OUT=out/shots; mkdir -p $OUT
xc list devices available | grep -E "iPhone|iPad" | head -20
PHONE=$(xc list devices available | grep -E "iPhone 1[5-9] Pro \(|iPhone 1[5-9] \(" | tail -1 | grep -oE "[0-9A-F-]{36}")
echo "Phone: $PHONE"
xc boot "$PHONE"; within 600 xcrun simctl bootstatus "$PHONE" -b
xc status_bar "$PHONE" override --time 9:41 --batteryState charged --batteryLevel 100
xc install "$PHONE" "$APP" || exit 1
fail=0
shot() { # name, words, seconds
  echo "$(date +%T) $1"
  xc terminate "$PHONE" $ID 2>/dev/null
  export SIMCTL_CHILD_NODERAFT_START="$2"; xc launch --stdout="$PWD/$OUT/$1.log" --stderr="$PWD/$OUT/$1.err" "$PHONE" $ID
  # (what the app takes, every five seconds: a leak shows as a number that only grows)
  local t=0; while [ $t -lt "${3:-8}" ]; do sleep 5; t=$((t+5)); ps -Ao rss,comm | grep -i "Noderaft.app/Noderaft" | grep -v grep | awk '{printf "%d MB ", $1/1024}'; done; echo
  xc io "$PHONE" screenshot "$OUT/$1.png"
  # (kept first: with pipefail a `grep -q` that finds it early makes the whole line fail)
  local running; running=$(xc spawn "$PHONE" launchctl list)
  [[ $running == *$ID* ]] || { echo "$1: the app is not running any more"; fail=1; }
}
shot first "" 25
shot home "ru" 10
shot editor "editor ru" 12
xc ui "$PHONE" appearance dark
shot editor_dark "editor ru" 12
shot settings_dark "settings ru" 8
xc ui "$PHONE" appearance light
shot resources "resources ru" 8
shot home_m3 "ru m3" 8
shot play "editor play ru" 15
shot plugin "editor plugin ru" 20
shot nearby "nearby ru" 8
# Phone and computer, for real: the app above stays open on its "Phone and computer" sheet
within 900 ./gradlew :composeApp:desktopTest --tests "app.maket.LanPhoneTest" -Pphone=127.0.0.1 --no-daemon || fail=1
xc io "$PHONE" screenshot "$OUT/nearby_after.png"
# (the test left a design with a video, 3D and glass on the phone: it is the newest one now)
shot editor_3d "editor ru" 45
shot play_video "editor play ru" 20
alive() { local r;  r=$(xc spawn "$PHONE" launchctl list); [[ $r == *$ID* ]] && echo "$(date +%T) $1: alive" || { echo "$(date +%T) $1: gone"; fail=1; }; }
alive "after its picture"; for i in $(seq 36); do sleep 5; alive "on its own $((i*5))"; done
xc io "$PHONE" screenshot "$OUT/play_video_later.png"
alive "after the second picture"; sleep 25
xc spawn "$PHONE" log show --last 3m --style compact --predicate 'process == "Noderaft" OR eventMessage CONTAINS "noderaft"' 2>/dev/null | tail -150 | cut -c1-400 > $OUT/system.log
ls -la ~/Library/Logs/DiagnosticReports | tail -5
find ~/Library/Logs/DiagnosticReports ~/Library/Developer/CoreSimulator/Devices/"$PHONE"/data/Library/Logs/CrashReporter -name "Noderaft*" -exec cp {} $OUT/ \; 2>/dev/null
xc shutdown "$PHONE"
# The same on an iPad (booted with the words still set, it would keep them for every start)
unset SIMCTL_CHILD_NODERAFT_START
PAD=$(xc list devices available | grep -E "iPad" | tail -1 | grep -oE "[0-9A-F-]{36}")
if [ -n "$PAD" ]; then
  PHONE=$PAD; xc boot "$PHONE"; within 600 xcrun simctl bootstatus "$PHONE" -b
  xc install "$PHONE" "$APP" && { shot ipad_first "ru" 25; shot ipad_editor "editor ru" 12; }
  xc shutdown "$PHONE"
fi
exit $fail

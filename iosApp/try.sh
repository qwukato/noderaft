#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the app on a simulator, opens its screens one after another and takes pictures of them (out/shots).
# Then the real thing: the desktop's side of the Wi-Fi link talks to the running iPhone app (LanPhoneTest).
set -uo pipefail
APP=${1:?path to Noderaft.app}
ID=io.github.qwukato.noderaft
OUT=out/shots; mkdir -p $OUT
xcrun simctl list devices available | grep -E "iPhone|iPad" | head -20
PHONE=$(xcrun simctl list devices available | grep -E "iPhone 1[5-9] Pro \(|iPhone 1[5-9] \(" | tail -1 | grep -oE "[0-9A-F-]{36}")
echo "Phone: $PHONE"
xcrun simctl boot "$PHONE"; xcrun simctl bootstatus "$PHONE" -b
xcrun simctl status_bar "$PHONE" override --time 9:41 --batteryState charged --batteryLevel 100
xcrun simctl install "$PHONE" "$APP" || exit 1
fail=0
shot() { # name, words, seconds
  xcrun simctl terminate "$PHONE" $ID 2>/dev/null
  SIMCTL_CHILD_NODERAFT_START="$2" xcrun simctl launch --stdout="$PWD/$OUT/$1.log" --stderr="$PWD/$OUT/$1.err" "$PHONE" $ID
  sleep "${3:-8}"
  xcrun simctl io "$PHONE" screenshot "$OUT/$1.png"
  xcrun simctl spawn "$PHONE" launchctl list | grep -q $ID || { echo "$1: the app is not running any more"; fail=1; }
}
shot first "" 25
shot home "ru" 10
shot editor "editor ru" 12
xcrun simctl ui "$PHONE" appearance dark
shot editor_dark "editor ru" 12
shot settings_dark "settings ru" 8
xcrun simctl ui "$PHONE" appearance light
shot resources "resources ru" 8
shot home_m3 "ru m3" 8
shot nearby "nearby ru" 8
# Phone and computer, for real: the app above stays open on its "Phone and computer" sheet
./gradlew :composeApp:desktopTest --tests "app.maket.LanPhoneTest" -Pphone=127.0.0.1 --no-daemon || fail=1
xcrun simctl io "$PHONE" screenshot "$OUT/nearby_after.png"
find ~/Library/Logs/DiagnosticReports ~/Library/Developer/CoreSimulator/Devices/"$PHONE"/data/Library/Logs/CrashReporter -name "Noderaft*" -exec cp {} $OUT/ \; 2>/dev/null
xcrun simctl shutdown "$PHONE"
# The same on an iPad
PAD=$(xcrun simctl list devices available | grep -E "iPad" | tail -1 | grep -oE "[0-9A-F-]{36}")
if [ -n "$PAD" ]; then
  PHONE=$PAD; xcrun simctl boot "$PHONE"; xcrun simctl bootstatus "$PHONE" -b
  xcrun simctl install "$PHONE" "$APP" && { shot ipad_first "ru" 25; shot ipad_editor "editor ru" 12; }
  xcrun simctl shutdown "$PHONE"
fi
exit $fail

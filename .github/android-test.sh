#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-only
# Installs the app and its tests on the running emulator, runs them, collects pictures and the log (out/android).
OUT=out/android; mkdir -p $OUT
APK=$(find composeApp/build/outputs/apk -name "*debug.apk" -not -path "*androidTest*" | head -1)
TEST=$(find composeApp/build/outputs/apk -name "*androidTest.apk" | head -1)
adb install -r -g "$APK" && adb install -r -g "$TEST" || exit 1
# (the gesture "back" is there only with gestures for navigation)
[ "${1:-0}" -ge 34 ] && adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural && sleep 12
adb logcat -c
adb shell settings put global hide_error_dialogs 1
(adb logcat > $OUT/logcat_all.txt 2>/dev/null &)
[ -n "$2" ] && (adb logcat -s Noderaft:I &)
timeout $([ -n "$2" ] && echo 1100 || echo 2100) adb shell am instrument -w -r ${2:+-e class app.maket.PhoneTest#$2} app.maket.test/androidx.test.runner.AndroidJUnitRunner | tee $OUT/result.txt
grep -E "Noderaft|AndroidRuntime|app\\.maket|MediaPlayer" $OUT/logcat_all.txt | tail -400 > $OUT/log.txt; grep -E " Noderaft|chromium|cr_" $OUT/logcat_all.txt | cut -c1-400 > $OUT/notes.txt; rm $OUT/logcat_all.txt
adb logcat -b crash -d | tail -120 > $OUT/crash.txt
for n in play_1 play_2 editor feed_0 feed_1 feed_2 shared_editor shared_home shared_junk solid_components plugin_window plugin_done plugin_folded near_2 near_6 near_24 plugin_aside fades bar_picked bar_end bar_all bar_tools bar_held bar_canvas bar_said type_dock type_text type_full back_dock back_dock2 back_sheet back_add back_menu back_dialog menu_settings menu_file add_el1 add_el2 add_ed1 add_ed2 add_ml1 add_ml2 add_md1 add_md2 motion_e_time motion_e_looks motion_e_props motion_e_mid motion_e_save motion_m_time motion_m_looks motion_m_props motion_m_mid motion_m_save motion_play hand_1 hand_2 hand_3 hand_4 hand_5 hand_6 hand_7 hand_8 hand_9 hand_10 hand_11 film_360_50 film_1080_50; do timeout 20 adb exec-out run-as app.maket cat cache/$n.png > $OUT/$n.png; done
grep -q "^OK (" $OUT/result.txt

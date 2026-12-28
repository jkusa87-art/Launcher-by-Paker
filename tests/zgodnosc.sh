#!/bin/bash
# Krótka próba na jednej wersji Androida. $1 = telewizor | telefon
P=io.github.jkusa87art.launcher; mkdir -p shots; N="$1-$(adb shell getprop ro.build.version.sdk | tr -d '\r')"; bad=0
ok(){ echo "OK   $N $1"; }; no(){ echo "BŁĄD $N $1"; bad=1; }
top(){ adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity|ResumedActivity:|mFocusedActivity'; }
wait_top(){ for i in $(seq 12); do top | grep -q "$P" && return 0; sleep 1; done; return 1; }
key(){ for k in "$@"; do adb shell input keyevent $k; sleep .6; done; }
adb shell settings put global hide_error_dialogs 1; adb logcat -c
adb install -r t.apk | tail -1
adb shell am start -W -n $P/.HomeActivity | grep -E 'TotalTime|Error'; sleep 10; adb exec-out screencap -p > shots/$N-1.png
if [ "$1" = telefon ]; then
  adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep -q $P && no "nadal ekran główny" || ok "nie zgłasza się jako ekran główny"
else
  key KEYCODE_BACK KEYCODE_BACK; sleep 1; wait_top && ok "działa" || no "nie działa: $(top)"
  key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_MENU; sleep 2; adb exec-out screencap -p > shots/$N-2.png; key KEYCODE_BACK
  for i in $(seq 20); do adb logcat -d -s Launcher | grep -q pasuje && break; sleep 2; done; adb logcat -d -s Launcher | tail -3; sleep 12; adb logcat -d -s Launcher | grep -qE "SSL|HTTP [45]" && no "tapety" || ok "tapety"; adb exec-out screencap -p > shots/$N-3.png
  adb shell settings put secure enabled_accessibility_services $P/$P.HomeKey; adb shell settings put secure accessibility_enabled 1; sleep 4
  adb shell am start -a android.settings.SETTINGS > /dev/null; sleep 4; top | grep -q $P && no "ustawienia się nie otworzyły"; key KEYCODE_HOME; sleep 2; wait_top && ok "Home przez usługę" || no "Home przez usługę: $(top)"
fi
adb logcat -d -s Launcher | grep -v beginning | tail -8
adb logcat -d | grep -A16 'FATAL EXCEPTION' | grep -B2 -A14 "$P" && no "awaria" || ok "bez awarii"
exit $bad

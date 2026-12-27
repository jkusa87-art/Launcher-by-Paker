#!/bin/bash
# Próba na prawdziwym obrazie Android TV: start, pilot, menu, tapety, przycisk Home, pamięć i czas startu.
P=io.github.jkusa87art.launcher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
shot(){ adb exec-out screencap -p > $S/$1.png; }
top(){ adb shell dumpsys activity activities | grep -m1 -E 'mResumedActivity|topResumedActivity|ResumedActivity:'; }
key(){ for k in "$@"; do adb shell input keyevent $k; sleep .4; done; }
adb shell settings put global hide_error_dialogs 1
echo "Android $(adb shell getprop ro.build.version.release), $(adb shell wm size)"
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb shell "settings put system time_12_24 24"; adb logcat -c
echo "--- źródło tapet"; UA="LauncherByPaker/test (https://pakersoft.com; pakersoft@gmail.com)"; Q="https://commons.wikimedia.org/w/api.php?format=json&action=query"
curl -s -A "$UA" "$Q&list=categorymembers&cmtype=file&cmlimit=3&cmtitle=Category%3AFeatured%20pictures%20of%20landscapes" | head -c 500; echo
curl -s -A "$UA" "$Q&prop=imageinfo&iiprop=url%7Csize%7Cextmetadata&iiextmetadatafilter=Artist%7CLicenseShortName&iiurlwidth=1920&titles=File%3AHvannhagi%209.jpg" | head -c 1200; echo; adb shell ping -c1 -W3 commons.wikimedia.org | tail -3
echo "--- widok z przykładowymi wejściami (tylko wersja debug)"
adb shell am start -W -n $P/.HomeActivity --ez demo true; sleep 4; shot 1-pierwsze-uruchomienie
key KEYCODE_DPAD_CENTER; sleep 3; shot 1b-domyslny; echo "po Ustaw jako domyślny: $(top)"; key KEYCODE_BACK; sleep 1; shot 1c-odmowa; key KEYCODE_BACK; sleep 1; echo "dalej: $(top)"
adb shell am force-stop $P; adb shell "run-as $P sed -i 's#</map>#<string name=\"lang\">pl</string></map>#' shared_prefs/launcher.xml"; adb shell am start -W -n $P/.HomeActivity --ez demo true > /dev/null; sleep 2
for i in $(seq 40); do n=$(adb shell run-as $P ls files/wall 2>/dev/null | grep -c '^p.*jpg'); [ "$n" -ge 2 ] && break; sleep 3; done
[ "${n:-0}" -ge 1 ] && ok "tapety z internetu: $n" || no "tapety się nie pobrały"
adb logcat -d -s Launcher | tail -8; adb shell run-as $P ls -la files/wall; sleep 2; shot 2-start; key KEYCODE_DPAD_UP KEYCODE_MENU KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER; key KEYCODE_DPAD_DOWN; sleep 3; shot 2b-nastepna-tapeta
key KEYCODE_DPAD_UP; shot 3-wejscia; key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT; shot 4-wejscia-prawo
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN; sleep 1; shot 5-dol
key KEYCODE_MENU; sleep 1; shot 6-ustawienia; key KEYCODE_BACK
key KEYCODE_DPAD_UP KEYCODE_MENU; sleep 1; shot 7-menu-kafelka; key KEYCODE_BACK
echo "--- plik wydania (zmniejszony przez R8)"
adb uninstall $P > /dev/null
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); keytool -genkeypair -keystore t.jks -storepass proba123 -alias t -dname CN=t -keyalg RSA -validity 9 2>/dev/null
$bt/apksigner sign --ks t.jks --ks-pass pass:proba123 --out t.apk android/app/build/outputs/apk/release/app-release-unsigned.apk; ls -la t.apk
adb install -r t.apk
adb shell am start -W -n $P/.HomeActivity | tee start.txt; sleep 5; key KEYCODE_BACK; sleep 2
adb shell am force-stop $P; sleep 1; echo "--- drugi, zimny start"; adb shell am start -W -n $P/.HomeActivity | grep -E 'TotalTime|State'; sleep 12
top | grep -q $P/.HomeActivity && ok "ekran główny działa" || no "ekran główny: $(top)"
adb shell dumpsys meminfo $P | grep -E 'TOTAL|Graphics|Java Heap|Native Heap' | head -6; shot 8-wydanie
echo "--- przycisk Home przez usługę ułatwień dostępu"
key KEYCODE_HOME; sleep 2; echo "bez usługi: $(top)"
adb shell settings put secure enabled_accessibility_services $P/$P.HomeKey; adb shell settings put secure accessibility_enabled 1; sleep 3
adb shell am start -a android.settings.SETTINGS > /dev/null; sleep 3; echo "ustawienia: $(top)"; key KEYCODE_HOME; sleep 3
top | grep -q $P && ok "Home otwiera launcher (usługa)" || no "Home przez usługę: $(top)"
STOCK=$(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep / | grep -v -e $P -e Fallback -e settings | head -1 | tr -d ' \r'); echo "fabryczny: $STOCK"
if [ -n "$STOCK" ]; then
  adb shell am start -W -n "$STOCK" > /dev/null; sleep 4
  top | grep -q $P && ok "fabryczny ekran zastąpiony launcherem" || no "zostaje fabryczny: $(top)"
fi
adb shell settings put secure enabled_accessibility_services '""'; sleep 1
echo "--- przycisk Home jako ekran domyślny"
adb shell cmd package set-home-activity $P/.HomeActivity; adb shell am start -a android.settings.SETTINGS > /dev/null; sleep 3; key KEYCODE_HOME; sleep 3
top | grep -q $P && ok "Home otwiera launcher (domyślny)" || echo "INFO ten telewizor nie pozwala zmienić domyślnego: $(top)"
adb logcat -d | grep -E 'FATAL EXCEPTION|ANR in '"$P" -A12 | grep -B2 -A12 $P && no "awaria w logu" || ok "bez awarii"
adb logcat -d -s Launcher | tail -5
exit $bad

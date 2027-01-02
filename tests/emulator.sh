#!/bin/bash
# Próba na prawdziwym obrazie Android TV: start, pilot, menu, tapety, przycisk Home, pamięć i czas startu.
P=io.github.jkusa87art.launcher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
jez(){ echo "<map><string name=\"lang\">$1</string>$2</map>" > jez.xml; adb push jez.xml /data/local/tmp/ > /dev/null; adb shell chmod 644 /data/local/tmp/jez.xml; adb shell "run-as $P sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/jez.xml shared_prefs/launcher.xml'"; }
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
adb shell am force-stop $P; jez pl; adb shell am start -W -n $P/.HomeActivity --ez demo true > /dev/null; sleep 2
for i in $(seq 40); do n=$(adb shell run-as $P ls files/wall 2>/dev/null | grep -c '^p.*jpg'); [ "$n" -ge 2 ] && break; sleep 3; done
[ "${n:-0}" -ge 1 ] && ok "tapety z internetu: $n" || no "tapety się nie pobrały"
adb logcat -d -s Launcher | tail -8; adb shell run-as $P ls -la files/wall; sleep 2; shot 2-start; key KEYCODE_DPAD_UP KEYCODE_MENU KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER; key KEYCODE_DPAD_DOWN; sleep 3; shot 2b-nastepna-tapeta
key KEYCODE_DPAD_UP; shot 3-wejscia; key KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT; shot 4-wejscia-prawo
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN; sleep 1; shot 5-dol
key KEYCODE_MENU; sleep 1; shot 6-ustawienia; key KEYCODE_BACK
key KEYCODE_DPAD_UP KEYCODE_MENU; sleep 1; shot 7-menu-kafelka; key KEYCODE_BACK
echo "--- nowe funkcje 0.2 (stukanie po napisach)"
t(){ python3 tests/stuk.py "$@"; }; jest(){ python3 tests/stuk.py --jest "$1"; }
has(){ python3 - "$1" <<'PY'
import subprocess,sys
subprocess.run('adb shell uiautomator dump /sdcard/u.xml',shell=True,capture_output=True)
sys.exit(0 if sys.argv[1] in subprocess.run('adb exec-out cat /sdcard/u.xml',shell=True,capture_output=True).stdout.decode('utf8','replace') else 1)
PY
}
go(){ adb shell am force-stop $P; adb shell am start -W -n $P/.HomeActivity --ez demo true "$@" > /dev/null; sleep 4; }
go; t "HDMI 1" dlugo; shot 10-menu-wejscia; t "Nazwa"; shot 11-nazwy; t "Dekoder"; sleep 1; has "Dekoder, HDMI 1" || has "Dekoder" && ok "nazwa wejścia" || no "nazwa wejścia"
t "YouTube" dlugo; t "Uruchamiaj po włączeniu telewizora"; adb shell am force-stop com.google.android.youtube.tv
t "Ustawienia launchera"; shot 12a-menu; t "Język"; shot 12b-jezyki; jest "Deutsch" && ok "języki w menu ustawień" || no "języki w menu ustawień"; t "Ustawienia launchera"; shot 12-ustawienia; key 20 20 20 20 20 20 20 20 20 20 20; t "Blokada PIN*"; shot 13-pin-opis; t "Ustaw PIN"; key 9 10 11 12; sleep 1; key 9 10 11 12; sleep 2
t "Play Store" dlugo; shot 14-pin; key 9 10 11 11; sleep 1; has "Zły PIN" && ok "zły PIN odrzucony" || no "zły PIN"; key 9 10 11 12; sleep 1; t "Zablokuj PIN-em"; sleep 2; shot 15-klodka
t "Play Store"; sleep 2; has "Podaj PIN" && ok "zablokowana aplikacja pyta o PIN" || no "blokada aplikacji"; key KEYCODE_BACK
adb shell am start -n $P/.HomeActivity --ez woke true > /dev/null; sleep 6; echo "po wybudzeniu: $(top)"; adb shell dumpsys activity activities | grep -q "com.google.android.youtube.tv" && ok "uruchamianie po włączeniu" || no "uruchamianie po włączeniu"
adb shell am force-stop com.google.android.youtube.tv
go; t "Ustawienia launchera"; key 9 10 11 12; sleep 1; t "Ustawienia launchera"; for i in $(seq 18); do key KEYCODE_DPAD_DOWN; done; t "Zapisz kopię ustawień"; sleep 2; t "Dekoder" dlugo; key 9 10 11 12; sleep 1; t "Nazwa"; t "Nazwa z telewizora"; sleep 2; t "Ustawienia launchera"; key 9 10 11 12; sleep 1; t "Ustawienia launchera"; for i in $(seq 19); do key KEYCODE_DPAD_DOWN; done; t "Wczytaj kopię ustawień"; t "Wczytaj"; sleep 4; adb shell am force-stop $P; go; has "Dekoder" && ok "kopia wczytana z pamięci" || no "kopia z pamięci"; adb shell ls -la "/sdcard/Download/Paker/Launcher\ TV/"; adb shell cat "/sdcard/Download/Paker/Launcher\ TV/Launcher-TV-kopia.json"
adb shell pm clear $P > /dev/null; adb shell am start -W -n $P/.HomeActivity --ez demo true > /dev/null; sleep 4; key KEYCODE_BACK; t "Launcher settings"; t "Launcher settings"; sleep 1
shot 16-bez-kopii

echo "--- kopia otwarta z menedżera plików"; id=$(adb shell content query --uri content://media/external/downloads --projection _id:_display_name | grep Launcher-TV | sed 's/.*_id=\([0-9]*\).*/\1/' | tail -1)
adb shell am start -a android.intent.action.VIEW -t application/json -d content://media/external/downloads/$id --grant-read-uri-permission -n $P/.ImportActivity 2>&1 | tail -1; sleep 3; shot 17b-z-pliku; t "Load"; sleep 4; adb shell am force-stop $P; go; has "Dekoder" && ok "kopia wczytana z pliku po wyczyszczeniu danych" || no "kopia z pliku"; shot 17-po-kopii
echo "--- kontynuuj oglądanie"
adb shell pm grant $P android.permission.READ_TV_LISTINGS; adb shell content insert --uri content://android.media.tv/watch_next_program --bind type:i:0 --bind watch_next_type:i:0 --bind title:s:Film --bind episode_title:s:Odcinek --bind last_engagement_time_utc_millis:l:1766000000000 --bind intent_uri:s:test 2>&1 | tail -3
adb shell content query --uri content://android.media.tv/watch_next_program 2>&1 | head -3 | cut -c1-300
adb shell am force-stop $P; jez pl '<boolean name="next" value="true" />'; go; has "Film" && ok "kontynuuj oglądanie: widać tytuł innej aplikacji" || echo "INFO kontynuuj oglądanie: tytuł niewidoczny"; shot 18-kontynuuj; adb logcat -d -s Launcher | tail -4
echo "--- przezroczystość kafelków"
adb shell am force-stop $P; jez pl; for r in Radio-by-Paker/Radio IPTV-by-Paker/IPTV; do curl -fsSL -o b.apk https://github.com/jkusa87-art/${r%/*}/releases/latest/download/${r#*/}-Android.apk && adb install -r b.apk | tail -1; done # banery z ciemnym tłem
go; key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN; shot 22-szklo-40; t "Ustawienia launchera"; t "Ustawienia launchera"; t "Przezroczystość kafelków*"; key 22 22 22; sleep 1; shot 23-suwak; has "Przezroczystość kafelków: 60%" && ok "suwak przezroczystości" || no "suwak przezroczystości"
key 22 22 22; sleep 1; shot 24-szklo-100; key 21 21 21 21 21 21 21 21 21 21; sleep 1; shot 25-szklo-0; key 22 22 22 22 KEYCODE_DPAD_CENTER; sleep 1; has "Przezroczystość kafelków" && no "OK nie zamyka suwaka" || ok "OK zamyka suwak"
t "Ustawienia launchera"; t "Ustawienia launchera"; has "Przezroczystość kafelków: 40%" && ok "przezroczystość zapamiętana" || no "przezroczystość niezapamiętana"; key KEYCODE_BACK
echo "--- 0.4: matowe szkło, kafelki, pogoda, powitanie"
curl -s -A "$UA" "https://pl.wikipedia.org/w/api.php?format=json&formatversion=2&action=query&generator=prefixsearch&gpslimit=5&redirects=1&prop=coordinates%7Cdescription&coprop=type%7Cglobe&colimit=20&gpssearch=Krasocin" | head -c 700; echo
adb shell am force-stop $P; jez pl '<int name="glass" value="80" />'; go; shot 30-szklo-80
t "Ustawienia launchera"; t "Ustawienia launchera"; t "Matowe szkło*"; sleep 1; shot 31-bez-szkla; t "Ustawienia launchera"; t "Ustawienia launchera"; has "Matowe szkło: wyłączone" && ok "wyłączenie szkła" || no "wyłączenie szkła"; t "Matowe szkło*"; sleep 1
t "Ustawienia launchera"; t "Ustawienia launchera"; t "Kafelki aplikacji*"; t "ikona i nazwa"; sleep 3; shot 32-ikony
t "Ustawienia launchera"; t "Ustawienia launchera"; key 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20; t "Pogoda*"; sleep 1; shot 33-miasto; adb shell input text Krasocin; sleep 1; key 66; sleep 5; shot 34-wyniki; t "Krasocin*" || no "wyszukiwanie miasta"; sleep 6
adb logcat -d -s Launcher | grep -q "pogoda: [-0-9]" && ok "pogoda" || no "pogoda: $(adb logcat -d -s Launcher | grep -E 'pogoda|miasto' | tail -2)"; shot 35-pogoda
adb shell am force-stop $P; adb shell am start -W -n $P/.HomeActivity --ez demo true --ez hello true > /dev/null; sleep 1.5; shot 36-powitanie; sleep 5; shot 37-po-powitaniu
adb shell am force-stop $P; adb shell am start -W -n $P/.HomeActivity --ez demo true --ez hello true > /dev/null; sleep 1; key 20; sleep 1; has "Pogoda" ; shot 38-powitanie-przerwane
key 20 20 20 20 20; sleep 1; shot 39-dol; adb shell dumpsys gfxinfo $P reset > /dev/null; for i in 1 2 3; do key 19 19 19 20 20 20; done; adb shell dumpsys gfxinfo $P | grep -E 'Total frames|Janky frames:|50th|90th'
echo "--- zakładki po lewej"
go; key 21; sleep 1; shot 50-zakladki; python3 - <<'PY' && ok "pilot wchodzi na zakładki" || no "pilot nie wchodzi na zakładki"
import subprocess,sys,re
subprocess.run('adb shell uiautomator dump /sdcard/u.xml',shell=True,capture_output=True)
t=subprocess.run('adb exec-out cat /sdcard/u.xml',shell=True,capture_output=True).stdout.decode('utf8','replace')
n=[x for x in re.findall(r'<node [^>]*>',t) if 'focused="true"' in x]; print([re.search(r'content-desc="([^"]*)"',x)[1] for x in n]); sys.exit(0 if any('Zakładki: ' in x for x in n) else 1)
PY
key 23; sleep 6; top | grep -q "$P/" && no "zakładka nie otwiera aplikacji: $(top)" || ok "zakładka otwiera aplikację: $(top)"; key 3; adb shell am start -W -n $P/.HomeActivity > /dev/null; sleep 2
key 21; key 20 20 20 20; key 23; sleep 1; shot 51-nowa-zakladka; has "Aplikacja w zakładce" && ok "nowa zakładka" || no "nowa zakładka"; key 4; key 22 22; sleep 1; shot 52-powrot-na-kafelki
echo "--- wybudzenie po minucie"; key 3; adb shell am start -W -n $P/.HomeActivity > /dev/null; sleep 1; adb logcat -c; key 223; sleep 45; key 224; sleep 2; shot 40-wybudzenie; adb logcat -d -s Launcher | grep -q powitanie && ok "powitanie po wybudzeniu" || no "powitanie po wybudzeniu: $(top)"; sleep 5; shot 41-po-wybudzeniu
echo "--- bezczynność i telefon"
go --ez idle true; sleep 7; shot 19-bezczynnosc; key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN; sleep 1; shot 20-powrot
t "Ustawienia launchera"; t "Ustawienia launchera"; for i in 1 2 3; do key 20; done; t "Motyw*"; shot 21-motywy; t "Ocean"; sleep 4; shot 21b-ocean; t "Ustawienia launchera"; t "Ustawienia launchera"; for i in 1 2 3; do key 20; done; jest "Motyw: Ocean" && ok "motyw" || no "motyw"; key KEYCODE_BACK
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 $P && no "awaria (debug)"
echo "--- plik wydania (zmniejszony przez R8)"
adb uninstall $P > /dev/null
. tests/aktualizacja.sh
adb uninstall $P > /dev/null; ls -la t.apk
adb install -r t.apk
adb shell am start -W -n $P/.HomeActivity | tee start.txt; sleep 5; key KEYCODE_BACK; sleep 2
adb shell am force-stop $P; sleep 1; echo "--- drugi, zimny start"; adb shell am start -W -n $P/.HomeActivity | grep -E 'TotalTime|State'; sleep 12
top | grep -q $P/.HomeActivity && ok "ekran główny działa" || no "ekran główny: $(top)"
sleep 5; a=$(adb shell cat /proc/$(adb shell pidof $P)/stat | awk '{print $14+$15}'); sleep 20; b=$(adb shell cat /proc/$(adb shell pidof $P)/stat | awk '{print $14+$15}'); echo "procesor w spoczynku: $((b-a)) setnych sekundy w 20 s"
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
adb shell cmd package set-home-activity $P/.Home; adb shell am start -a android.settings.SETTINGS > /dev/null; sleep 3; key KEYCODE_HOME; sleep 3
top | grep -q $P && ok "Home otwiera launcher (domyślny)" || echo "INFO ten telewizor nie pozwala zmienić domyślnego: $(top)"
adb logcat -d | grep -E 'FATAL EXCEPTION|ANR in '"$P" -A12 | grep -B2 -A12 $P && no "awaria w logu" || ok "bez awarii"
adb logcat -d -s Launcher | tail -5
exit $bad

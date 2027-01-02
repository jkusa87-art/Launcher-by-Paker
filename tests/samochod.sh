#!/bin/bash
# Próba na emulatorze z ekranem jak w radiu: ekran główny i podział ekranu trzema sposobami.
P=io.github.jkusa87art.launcher; O=io.github.jkusa87art.carlauncher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
shot(){ adb exec-out screencap -p > $S/$1.png; }
adb shell settings put global hide_error_dialogs 1
adb shell wm size 1920x720; adb shell wm density 200; adb shell settings put system accelerometer_rotation 0; sleep 4
echo "Android $(adb shell getprop ro.build.version.release), $(adb shell wm size | tail -1)"
for r in Radio-by-Paker/Radio Video-by-Paker/Video; do curl -fsSL -o a.apk https://github.com/jkusa87-art/${r%/*}/releases/latest/download/${r#*/}-Android.apk && adb install -r -g a.apk | tail -1; done
adb install -r android/app/build/outputs/apk/debug/app-debug.apk | tail -1
adb shell am start -W -n $P/.HomeActivity --es kind CAR > /dev/null; sleep 3
adb shell pm grant io.github.jkusa87art.radio android.permission.POST_NOTIFICATIONS 2>/dev/null
main(){ adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tail -1 | tr -d '\r' | sed -E 's#^([^/]+)/\.#\1/\1.#'; }
R=$(main io.github.jkusa87art.radio); V=$(main io.github.jkusa87art.video); M=$(main com.google.android.apps.maps); C=$(main com.android.chrome); T=$(main com.android.settings)
echo "radio=$R wideo=$V mapy=$M chrome=$C"; case "$M" in *apps.maps/*) L=$M;; *) L=$T; echo "INFO brak Map w obrazie, po lewej Ustawienia";; esac
home(){ adb shell am start -W -n $P/.HomeActivity "$@" > /dev/null; }
# strona: położenie widocznego okna aplikacji
side(){ adb shell dumpsys activity activities > d.txt; python3 - "$1" <<'PY'
import re,sys
t=open('d.txt',encoding='utf8',errors='replace').read(); p=sys.argv[1]; out='brak'; half=None
for b in re.split(r'\n\s+\* Task\{',t)[1:]:
    h=b.split('\n',1)[0]
    box=next((q for q in (tuple(map(int,z)) for z in re.findall(r'(?:mBounds=Rect\(|bounds=\[)(-?\d+), ?(-?\d+)(?: - |\]\[)(-?\d+), ?(-?\d+)',b)) if q[2]>q[0]),None)
    if 'multi-window' in h and ' A=' not in h: half=box  # połowa ekranu; zadania w środku nie zawsze mają własny rozmiar
    if ':'+p+' ' not in h or 'visible=true' not in h: continue
    if 'multi-window' in h and (box or half): x=(box or half)[0]; out='lewa' if x<300 else 'prawa'; break
    m=re.search(r'mode=([\w-]+)',h); r=re.search(r'mBounds=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)',b) or re.search(r'bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]',b)
    if r:
        x,y,X,Y=map(int,r.groups()); out='pełny' if X-x>1500 or X-x==0 else ('lewa' if x<300 else 'prawa'); break
print(out)
PY
}
check(){ local a b; a=$(side ${2%%/*}); b=$(side ${3%%/*}); [ "$a" = lewa ] && [ "$b" = prawa ] && ok "$1: $a/$b" || { no "$1: lewa aplikacja=$a, prawa=$b"; grep -E "^ +\* Task\{" d.txt | grep -v "type=home" | sed -E "s#U=0.*visible=(true|false) .*mode=([a-z-]+).*sz=#\1 \2 #" | cut -c1-110 | head -9; }; }
home; sleep 6; shot 1-ekran
adb shell cmd package set-home-activity $P/.Home | tail -1
echo '<map><string name="lang">pl</string><string name="weather">50.85;19.97;Włoszczowa</string></map>' > pl.xml; adb push pl.xml /data/local/tmp/ > /dev/null; adb shell chmod 644 /data/local/tmp/pl.xml
adb shell am force-stop $P; adb shell "run-as $P sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/pl.xml shared_prefs/carlauncher.xml; echo \"<map><string name=\\\"lang\\\">pl</string></map>\" > shared_prefs/launcher.xml'"
adb shell settings put system time_12_24 24
home; sleep 3
# pierwsze uruchomienia tych programów trwają długo, więc najpierw je otwieramy
for x in $L $R $V; do adb shell am start -n $x > /dev/null; sleep 9; done
n=0; t(){ n=$((n+1)); adb shell input keyevent 3; sleep 2; home --es set "'$1|$2'" --ei way ${3:-1}; sleep ${4:-10}; check "$n. ${1%%/*} | ${2%%/*} (sposób ${3:-1})" $1 $2; shot 2-$(printf %02d $n); }
t $L $R; t $L $V; t $L $V; t $R $L; t $L $R; t $V $L; t $L $V; t $R $V; t $V $R; t $L $R; t $C $V; t $L $V
adb shell am start -n $R > /dev/null; sleep 3; t $L $R; adb shell am start -n $L > /dev/null; sleep 3; t $L $V; adb shell am force-stop ${V%%/*}; t $L $V
echo "--- losowa kolejność"; for x in "$V $R" "$R $V" "$C $R" "$R $C" "$L $C" "$C $L" "$V $C" "$L $R" "$L $V"; do t $x; done
t $L $R; adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 3; shot 4-wstecz; t $L $V
echo "--- pozostałe sposoby (dla porównania)"; keep=$bad; for w in 3; do t $L $R $w; t $L $V $w; t $R $L $w; done; bad=$keep
echo "--- jak po uruchomieniu auta: aplikacja w tle, potem ostatni zestaw"
t $L $R; adb shell input keyevent 3; sleep 2; adb shell am force-stop $P; adb shell appops set $P SYSTEM_ALERT_WINDOW allow; home --es boot "'$T'"; sleep 4; shot 5-start-auta; sleep 4; echo "w tle: $(side ${T%%/*})"; sleep 12; check "start auta" $L $R; shot 5-start-auta-po
adb shell input keyevent 3; sleep 3; shot 6-wznow
adb shell input tap 170 640; sleep 2; shot 7-ustawienia; adb shell input keyevent 4
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 $P && no "awaria" || ok "bez awarii"
adb logcat -d -s CarLauncher | tail -30; adb logcat -d | grep -i 'Background activity start' | tail -5
echo "--- pogoda i pasek Map"
adb logcat -d -s CarLauncher | grep -q 'pogoda pobrana' && ok "pogoda dla miasta" || no "pogoda dla miasta"
tap(){ adb shell uiautomator dump /sdcard/u.xml > /dev/null; adb pull /sdcard/u.xml u.xml > /dev/null 2>&1; local p; p=$(python3 - "$1" <<'PY'
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml',encoding='utf8').read()):
    if re.search(r'(text|content-desc)="%s"'%re.escape(sys.argv[1]),n):
        a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
); [ -n "$p" ] && adb shell input tap $p || no "nie widać „$1”"; }
front(){ adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | grep -q "$1"; }
adb shell am force-stop com.google.android.apps.maps; home; sleep 3
tap "Stacje paliw"; sleep 12; front apps.maps && ok "skrót do stacji otwiera Mapy" || no "skrót do stacji"; shot 9-stacje; adb shell input keyevent 3; sleep 3
tap "Dom"; sleep 3; shot 9-dom-adres; adb shell input text "Warszawa"; adb shell input keyevent 66; sleep 3; adb shell "run-as $P cat shared_prefs/carlauncher.xml" | grep -q Warszawa && ok "adres domu zapisany" || no "adres domu"
tap "Dom"; sleep 12; front apps.maps && ok "Dom otwiera nawigację" || no "Dom"; shot 9-nawigacja; adb shell input keyevent 3; sleep 3
tap "Szukaj w Mapach"; sleep 3; adb shell input text "apteka"; shot 9-szukaj; adb shell input keyevent 66; sleep 8; front apps.maps && ok "szukanie otwiera Mapy" || no "szukanie"; adb shell input keyevent 3; sleep 3
tap "Szukaj głosem"; sleep 4; shot 9-glos; adb shell input keyevent 4; home; sleep 2
adb shell am force-stop $P; adb shell pm grant $P android.permission.ACCESS_COARSE_LOCATION; adb shell settings put secure location_mode 3; adb shell appops set com.android.shell android:mock_location allow
adb shell cmd location providers add-test-provider network; adb shell cmd location providers set-test-provider-enabled network true; adb shell cmd location providers set-test-provider-location network --location 50.85,19.97
adb shell "run-as $P sed -i 's/>50.85;19.97;[^<]*</>here</' shared_prefs/carlauncher.xml; run-as $P rm -f shared_prefs/device.xml"; adb logcat -c; home; for i in 1 2 3; do adb shell cmd location providers set-test-provider-location network --location 50.85,19.97; sleep 4; done; home; sleep 6; shot 9-pogoda-tu
adb logcat -d -s CarLauncher | grep -q 'pogoda pobrana' && ok "pogoda tam, gdzie auto" || { no "pogoda z położenia"; adb logcat -d -s CarLauncher | tail -5; adb shell dumpsys location | grep -iE 'last location|provider \[' | head; }
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 $P && no "awaria" || ok "bez awarii (2)"
echo "--- motywy"; n=0
for k in "1 0" "3 0" "0 0"; do set -- $k; n=$((n+1)); adb shell am force-stop $P; adb shell "run-as $P sh -c 'echo \"<map><string name=\\\"lang\\\">pl</string><int name=\\\"skin\\\" value=\\\"$1\\\" /></map>\" > shared_prefs/launcher.xml'"; home; sleep 3; shot 10-motyw-$n; done
tap "Ustawienia"; sleep 2; shot 11-ustawienia; adb shell input keyevent 4
echo "--- przejście ze starego launchera do samochodu"
adb uninstall $P > /dev/null; adb install -r samochod/android/app/build/outputs/apk/debug/app-debug.apk | tail -1
adb push pl.xml /data/local/tmp/ > /dev/null; sed -i 's#</map>#<string name="home">Kielce</string><boolean name="guard" value="false" /></map>#' pl.xml; adb push pl.xml /data/local/tmp/ > /dev/null
adb shell "run-as $O sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/pl.xml shared_prefs/carlauncher.xml'"; adb shell am start -W -n $O/.HomeActivity > /dev/null; sleep 6; shot 12-stary-pyta
python3 tests/stuk.py --jest "częścią programu" && ok "stary launcher proponuje nowy" || no "stary launcher nie proponuje"; adb shell input keyevent 4
adb install -r android/app/build/outputs/apk/debug/app-debug.apk | tail -1; adb shell am start -W -n $P/.HomeActivity > /dev/null; sleep 5; shot 13-po-przejsciu
adb shell "run-as $P cat shared_prefs/carlauncher.xml" | grep -q Kielce && ok "ustawienia przeniesione" || { no "ustawienia nieprzeniesione"; adb logcat -d | grep -iE 'ustawienia|SecurityException' | tail -5; }
adb shell "run-as $P cat shared_prefs/launcher.xml" | grep -q '>pl<' && ok "język przeniesiony" || no "język"
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 io.github.jkusa87art && no "awaria" || ok "bez awarii (3)"
exit $bad

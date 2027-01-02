#!/bin/bash
# Zakładki na emulatorze: w samochodzie (1920x720) i na telefonie, także uchwyt nad innymi aplikacjami.
P=io.github.jkusa87art.launcher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
shot(){ adb exec-out screencap -p > $S/z-$1.png; }
home(){ adb shell am start -W -n $P/.HomeActivity "$@" > /dev/null; }
main(){ adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tail -1 | tr -d '\r' | sed -E 's#^([^/]+)/\.#\1/\1.#'; }
side(){ adb shell dumpsys activity activities > d.txt; python3 - "$1" <<'PY'
import re,sys
t=open('d.txt',encoding='utf8',errors='replace').read(); p=sys.argv[1]; out='brak'
W=int(re.search(r'mAppBounds=Rect\(\d+, \d+ - (\d+)',t)[1])
for b in re.split(r'\n\s+\* Task\{',t)[1:]:
    h=b.split('\n',1)[0]
    if ':'+p+' ' not in h or 'visible=true' not in h: continue
    r=re.search(r'mBounds=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)',b) or re.search(r'bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]',b)
    if r: x,y,X,Y=map(int,r.groups()); out='pełny' if X-x==0 or X-x>W*.8 and y<200 and Y-y>300 and not re.search('multi-window',h) else 'lewa' if x<W*.2 else 'prawa'; break
print(out)
PY
}
pair(){ local a b; a=$(side ${L%%/*}); b=$(side ${R%%/*}); [ "$a" = lewa ] && [ "$b" = prawa ] && ok "$1: $a/$b" || no "$1: $a/$b"; }
one(){ local a; a=$(side ${V%%/*}); [ "$a" = pełny ] && ok "$1: $a" || { no "$1: $a"; grep -E '^ +\* Task\{' d.txt | head -6; }; }
desk(){ adb shell dumpsys activity activities | grep -m1 topResumedActivity | grep -q $P && ok "$1" || no "$1"; }
grip(){ adb shell dumpsys window windows | grep -q 'Zakładki'; }
adb shell settings put global hide_error_dialogs 1; adb shell settings put system time_12_24 24
adb shell wm size 1920x720; adb shell wm density 200; adb shell settings put system accelerometer_rotation 0; sleep 4
for r in Radio-by-Paker/Radio Video-by-Paker/Video; do curl -fsSL -o a.apk https://github.com/jkusa87-art/${r%/*}/releases/latest/download/${r#*/}-Android.apk && adb install -r -g a.apk | tail -1; done
adb install -r android/app/build/outputs/apk/debug/app-debug.apk | tail -1
home --es kind CAR; sleep 6; shot 01-pierwsze-uruchomienie
adb shell "run-as $P cat shared_prefs/carlauncher.xml" | grep -q 'name="tabs"' && ok "pierwsze zakładki założone" || no "pierwsze zakładki"
R=$(main io.github.jkusa87art.radio); V=$(main io.github.jkusa87art.video); M=$(main com.google.android.apps.maps); case "$M" in *apps.maps/*) L=$M;; *) L=$(main com.android.settings);; esac; echo "lewa=$L prawa=$R wideo=$V"
adb shell cmd package set-home-activity $P/.Home | tail -1
set_tabs(){ printf '<map><string name="lang">pl</string><string name="weather">off</string><boolean name="guard" value="false" /><string name="tabs">0;%s|%s&#10;4;%s&#10;7;%s|%s</string></map>' "$L" "$R" "$V" "$L" "$V" > c.xml; adb push c.xml /data/local/tmp/ > /dev/null; adb shell chmod 644 /data/local/tmp/c.xml
  adb shell am force-stop $P; adb shell "run-as $P sh -c 'cp /data/local/tmp/c.xml shared_prefs/carlauncher.xml; echo \"<map><string name=\\\"lang\\\">pl</string></map>\" > shared_prefs/launcher.xml'"; }
set_tabs; for x in $L $R $V; do adb shell am start -n $x > /dev/null; sleep 9; done; adb logcat -c
home; sleep 4; shot 02-samochod
sleep 6; for n in 1 2; do python3 tests/stuk.py "Zakładki: All Your Video*|Zakładki: Całe*"; sleep 2; python3 tests/stuk.py --jest "wyświetlanie nad innymi" && break; done; shot 03-pytanie-o-zgode; python3 tests/stuk.py --jest "wyświetlanie nad innymi" && ok "pytanie o zgodę" || no "pytanie o zgodę"; python3 tests/stuk.py "PÓŹNIEJ|Później|Later|LATER"; sleep 6; one "bez zgody otwiera aplikację"; grip && no "uchwyt bez zgody" || ok "bez zgody nie ma uchwytu"
adb shell am force-stop $P; adb shell "run-as $P sed -i '/tabsAsked/d' shared_prefs/device.xml"; home; sleep 8; python3 tests/stuk.py "Zakładki: All Your Video*|Zakładki: Całe*"; python3 tests/stuk.py "OK"; sleep 3; adb shell input keyevent 4; sleep 2
shot 03b-zablokowana-zgoda; python3 tests/stuk.py --jest "ustawienia z ograniczeniami" && ok "instrukcja odblokowania" || no "instrukcja odblokowania"; python3 tests/stuk.py "INFORMACJE O APLIKACJI|Informacje o aplikacji"; sleep 3; shot 03c-informacje
top(){ adb shell dumpsys activity activities | grep -m1 topResumedActivity; }
top | grep -q settings && ok "informacje o aplikacji" || no "informacje o aplikacji: $(top)"; adb shell input keyevent 4; sleep 3; shot 03d-znowu-zgoda; top | grep -q settings && ok "ponownie ekran zgody" || no "ponownie ekran zgody: $(top)"
adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell input keyevent 4; sleep 3; python3 tests/stuk.py --jest "ustawienia z ograniczeniami" && no "instrukcja mimo zgody" || ok "po zgodzie bez instrukcji"
adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell input keyevent 3; sleep 3; grip && no "uchwyt na pulpicie" || ok "na pulpicie nie ma uchwytu"
home --ei tab 1; sleep 11; pair "zakładka z parą"; grip && ok "pasek nad aplikacjami" || no "brak paska"; shot 04-para-i-uchwyt
# mały pasek w poziomie 1920x720, jednostka 1,5 px: domek, trzy zakładki i strzałka, od góry
y0(){ adb shell dumpsys window windows | grep -A45 'Zakładki' | grep -oE 'frame=\[[0-9]+,[0-9]+\]' | head -1 | grep -oE '[0-9]+\]' | tr -d ']'; }
c(){ local y; y=$(y0); adb shell input tap 40 $((y+$1)); }; DESK=37; T1=108; T2=178; T3=249; E1=331 # E1: pierwsza aplikacja pod zakładkami
hide(){ local f; f=$(adb shell dumpsys window windows | grep -A45 'Zakładki' | grep -oE 'frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | grep -oE '[0-9]+\]$' | tr -d ']'); adb shell input tap 40 $((f-26)); }
pv(){ local a b; a=$(side ${L%%/*}); b=$(side ${V%%/*}); [ "$a" = lewa ] && [ "$b" = prawa ] && ok "$1: $a/$b" || no "$1: $a/$b"; }
maps(){ adb logcat -b events -d | grep -E 'wm_(on_(stop|destroy|restart|create)_called|relaunch)' | grep -c "${L##*/}"; }
blank(){ adb shell dumpsys window windows | grep -A30 -E 'Window #.*(SideActivity|SplitActivity)' | grep -q 'isVisible=true'; }
adb logcat -b events -c; c $T3; sleep 5; pv "z pary na parę z tą samą mapą"; shot 05-podmiana; n=$(maps); [ "$n" = 0 ] && ok "mapa nie była ruszana" || { no "mapa ruszona: $n"; adb logcat -b events -d | grep "${L##*/}" | tail; }
adb logcat -d -s CarLauncher | grep -q podmiana && ok "podmiana zamiast układania" || no "podmiana zamiast układania"
adb logcat -b events -c; c $T1; sleep 5; pair "i z powrotem"; [ "$(maps)" = 0 ] && ok "mapa nadal nietknięta" || no "mapa ruszona w drodze powrotnej"; shot 05b-z-powrotem
for i in 1 2; do c $T3; sleep 4; pv "tam $i"; c $T1; sleep 4; pair "z powrotem $i"; done; [ "$(maps)" = 0 ] && ok "mapa nietknięta po sześciu przejściach" || no "mapa ruszona przy kolejnych przejściach"
c $E1; sleep 6; pv "aplikacja z paska zastępuje prawą połowę"; shot 05d-aplikacja-z-paska; [ "$(maps)" = 0 ] && ok "mapa nietknięta po ikonie z paska" || no "mapa ruszona ikoną z paska"
c $E1; sleep 6; pair "radio z paska wraca na prawą połowę"; shot 05e-radio-z-paska
c $T3; sleep 6; pv "po ikonach z paska zakładka działa"; c $T1; sleep 6; pair "i pierwsza zakładka też"
c $T1; sleep 11; pair "ta sama zakładka układa od nowa"
c $T3; sleep 5; adb shell am force-stop ${V%%/*}; sleep 4; shot 05c-po-zamknieciu; blank && no "po zamknięciu aplikacji zostało puste okno" || ok "po zamknięciu aplikacji bez pustego okna"
c $T2; sleep 9; one "z pary na jedną aplikację"; shot 06-jedna; c $E1; sleep 6; a=$(side ${R%%/*}); [ "$a" = pełny ] && ok "radio z paska na całym ekranie" || no "radio z paska na całym ekranie: $a"; shot 06b-radio-z-paska
c $T1; sleep 11; pair "z jednej aplikacji na parę"; shot 07-znowu-para
hide; sleep 2; shot 08-pasek-schowany; c $T3; sleep 3; adb shell "run-as $P cat shared_prefs/device.xml" | grep -q 'stripOpen" value="false"' && ok "pasek schowany" || no "pasek schowany"
G=$(adb shell dumpsys window windows | grep -A45 'Zakładki' | grep -oE 'frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); set -- $G; adb shell input tap 8 $((($2+$4)/2)); sleep 2; shot 08b-pasek-wrocil; adb shell "run-as $P cat shared_prefs/device.xml" | grep -q 'stripOpen" value="true"' && ok "pasek wrócił z uchwytu" || no "pasek wrócił z uchwytu"
c $DESK; sleep 4; desk "zakładka Pulpit"; grip && no "pasek został na pulpicie" || ok "pasek znika na pulpicie"; blank && no "puste okno na pulpicie" || ok "bez pustego okna na pulpicie"
home --ei tab 3; sleep 11; pv "z pulpitu na drugą parę"; c $T1; sleep 5; pair "i na pierwszą"
adb shell input keyevent 3; sleep 4; desk "Home z pary"
adb shell am force-stop $P; adb shell "run-as $P sed -i 's#</map>#<boolean name=\"tall\" value=\"true\" /></map>#' shared_prefs/carlauncher.xml"; home --ei tab 1; sleep 14; shot 08c-cala-wysokosc; grip && ok "pasek na całą wysokość" || no "pasek na całą wysokość"; hide; sleep 2; adb shell "run-as $P cat shared_prefs/device.xml" | grep -q 'stripOpen" value="false"' && ok "strzałka widoczna na całej wysokości" || no "strzałka na całej wysokości"; adb shell "run-as $P sed -i '/stripOpen/d' shared_prefs/device.xml"; adb shell input keyevent 3; sleep 4; adb shell am force-stop $P; adb shell "run-as $P sed -i -E 's#<boolean name=.tall.[^>]*>##' shared_prefs/carlauncher.xml"; home; sleep 5
home --ei tab 2; sleep 6; one "zakładka z jedną"; adb shell input swipe 40 $(($(y0)+T1)) 40 80 600; sleep 1; shot 09-pasek-przesuniety; adb shell "run-as $P cat shared_prefs/device.xml" | grep barY && ok "miejsce paska zapamiętane" || no "miejsce paska"
adb shell input keyevent 3; sleep 3; python3 tests/stuk.py "Nowa zakładka"; sleep 1; shot 10-nowa; python3 tests/stuk.py "Radio by Paker"; sleep 1; shot 11-druga; python3 tests/stuk.py "Tylko jedna aplikacja"; sleep 2; shot 12-dodana
adb shell "run-as $P cat shared_prefs/carlauncher.xml" | grep -qE '#10;1;io.github.jkusa87art.radio' && ok "nowa zakładka zapisana" || { no "nowa zakładka"; adb shell "run-as $P cat shared_prefs/carlauncher.xml"; }
# droga z samochodu: mapa z radiem otwiera się z kafelka (albo po starcie auta), potem przełączanie z paska
for w in 0 2500; do adb shell input keyevent 3; sleep 4; home --es set "'$L|$R'" --ei slow $w; sleep $((11+w/500)); pair "zestaw z kafelka (opóźnienie $w ms)"; [ $w = 0 ] && shot 14-z-kafelka
for i in 1 2; do c $T3; sleep $((5+w/500)); pv "z kafelka na wideo ($w ms, $i)"; c $T1; sleep $((5+w/500)); pair "i znów radio ($w ms, $i)"; done
c $T1; sleep $((9+w/500)); pair "układanie od nowa ($w ms)"; blank && no "czarna połowa ($w ms)" || ok "bez czarnej połowy ($w ms)"; c $T3; sleep 1; c $T1; sleep $((12+w/500)); pair "dwa szybkie dotknięcia ($w ms)"; adb shell input keyevent 3; sleep 5; done
# przełączenie, zanim pierwszy zestaw zdąży się ułożyć
home --es set "'$L|$R'"; sleep 2; c $T3; sleep 12; pv "przełączenie w trakcie układania"; blank && no "czarna połowa w trakcie" || ok "bez czarnej połowy w trakcie"
for i in 1 2 3; do adb shell input keyevent 3; sleep 3; adb logcat -c; adb shell am force-stop ${L%%/*}; home --es set "'$L|$R'" --ei way 9; sleep 12; pair "pusta lewa połowa sama się wypełnia ($i)"; adb logcat -d -s CarLauncher | grep -q 'pusta połowa: lewa' && ok "pusta połowa zauważona ($i)" || no "pusta połowa niezauważona ($i)"; blank && no "puste okno na wierzchu" || true; [ $i = 1 ] && shot 13-wypelniona; done; adb logcat -d -s CarLauncher | tail -20
echo "--- telefon"
adb shell wm size 1080x2340; adb shell wm density 420; sleep 4; set_tabs; adb shell "run-as $P sed -i 's#>CAR<#>PHONE<#;s#</map>#<boolean name=\"welcome\" value=\"true\" /></map>#' shared_prefs/device.xml"; adb shell input keyevent 3; sleep 6; shot 20-telefon
home --ei tab 2; sleep 7; one "telefon: aplikacja"; shot 21-telefon-uchwyt
Y=$(adb shell dumpsys window windows | grep -A45 'Zakładki' | grep -oE 'frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | grep -oE '[0-9]+' | tr '\n' ' '); echo "uchwyt: $Y"; set -- $Y
[ -n "$4" ] && adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); sleep 1.5; shot 22-telefon-pasek; sleep 6
home --ei tab 1; sleep 11; shot 23-telefon-para; echo "para na telefonie: $(side ${L%%/*}) / $(side ${R%%/*})"
adb shell wm user-rotation lock 1; sleep 4; shot 24-telefon-bokiem; w=$(adb shell dumpsys window windows | grep -A45 "Zakładki" | grep -oE "frame=\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]" | head -1 | grep -oE "[0-9]+" | tr "\n" " "); set -- $w; [ -n "$4" ] && [ $(($4-$2)) -gt $(($3-$1)) ] && ok "po obróceniu uchwyt po lewej: $w" || no "uchwyt po obróceniu: $w"; adb shell wm user-rotation lock 0
adb shell input keyevent 3; sleep 3; desk "telefon: Home"; shot 25-telefon-pulpit
adb logcat -d -s CarLauncher | tail -120
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 $P && no "awaria" || ok "bez awarii"
exit $bad

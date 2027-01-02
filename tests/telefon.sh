#!/bin/bash
# Próba na emulatorze telefonu: ekran główny, menu Start, szukanie, foldery, widżety, motywy, PIN, zmiana rodzaju urządzenia i plik wydania.
P=io.github.jkusa87art.launcher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
shot(){ adb exec-out screencap -p > $S/t-$1.png; }
t(){ python3 tests/stuk.py "$@" || no "nie widać: $1"; }
jest(){ python3 tests/stuk.py --jest "$1"; }
key(){ for k in "$@"; do adb shell input keyevent $k; sleep .5; done; }
go(){ adb shell am start -W -n $P/.HomeActivity "$@" > /dev/null; sleep 3; }
pref(){ adb shell run-as $P cat shared_prefs/launcher.xml; }
adb shell settings put global hide_error_dialogs 1; adb shell settings put system time_12_24 24
for r in Radio-by-Paker/Radio IPTV-by-Paker/IPTV PDF-Reader-by-Paker/PDFReader QR-by-Paker/QR; do curl -fsSL -o b.apk https://github.com/jkusa87-art/${r%/*}/releases/latest/download/${r#*/}-Android.apk && adb install -r b.apk | tail -1; done
adb install -r android/app/build/outputs/apk/debug/app-debug.apk | tail -1; adb logcat -c
go; jest "Set as home screen" && ok "powitanie" || no "powitanie"; shot 01-powitanie
echo '<map><string name="lang">pl</string></map>' > pl.xml; adb push pl.xml /data/local/tmp/ > /dev/null; adb shell chmod 644 /data/local/tmp/pl.xml
adb shell am force-stop $P; adb shell "run-as $P sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/pl.xml shared_prefs/launcher.xml'"
go; shot 02-powitanie-pl; t "Ustaw jako ekran główny"; sleep 3; shot 03-rola; python3 tests/stuk.py "Launcher by Paker" ; python3 tests/stuk.py "Set as default|SET AS DEFAULT"; sleep 3
adb shell cmd package set-home-activity $P/.Home > /dev/null 2>&1; key 3; sleep 3; adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity' | grep -q $P && ok "Home otwiera launcher" || no "Home"
shot 04-ekran; pref | grep -o 'name="home">[^<]*' | head -c 400; echo
t "Menu Start"; sleep 1; shot 05-menu; jest "Wszystkie\|Aparat|Aparat" && ok "menu Start: skróty" || no "menu Start: skróty"
key 4; sleep 1; jest "Aparat" && no "Wstecz nie zamyka menu" || ok "Wstecz zamyka menu"
t "Szukaj"; sleep 2; adb shell input text "rad"; sleep 2; shot 06-szukanie; jest "Radio by Paker" && ok "szukanie" || { adb shell input keyevent 67; no "szukanie"; }
jest "Szukaj też w kontaktach" && ok "propozycja kontaktów" || no "propozycja kontaktów"; key 4 4 4; sleep 1
adb shell pm grant $P android.permission.READ_CONTACTS
adb shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n: ; id=$(adb shell content query --uri content://com.android.contacts/raw_contacts --projection _id | tail -1 | grep -oE '[0-9]+$' | tr -d '\r'); id=$(adb shell content query --uri content://com.android.contacts/raw_contacts --projection _id | sed -n 's/.*_id=\([0-9]*\).*/\1/p' | tail -1)
adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Zenon"; adb shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:123456789"
t "Szukaj"; sleep 1; adb shell input text "zen"; sleep 3; shot 07-kontakt; jest "Zenon" && ok "kontakty" || no "kontakty"; key 4 4 4
echo "--- folder i menu aplikacji"
t "Paker"; sleep 1; shot 08-folder; key 4; sleep 1
n=$(pref | grep -o 'name="home">[^<]*' | wc -c); t "Settings|Ustawienia" dlugo; sleep 1; shot 09-menu-aplikacji; jest "Usuń z tego ekranu" && ok "przytrzymanie otwiera menu" || no "menu aplikacji"; python3 tests/stuk.py "Usuń z tego ekranu"; sleep 2
m=$(pref | grep -o 'name="home">[^<]*' | wc -c); [ "$m" -lt "$n" ] && ok "usuwanie z ekranu" || no "usuwanie z ekranu ($n -> $m)"
python3 - <<'PY' > poz.txt
import re,subprocess
subprocess.run('adb shell uiautomator dump /sdcard/u.xml',shell=True,capture_output=True)
x=subprocess.run('adb exec-out cat /sdcard/u.xml',shell=True,capture_output=True).stdout.decode('utf8','replace'); o=[]
for w in ('Photos|Zdjęcia','Calendar|Kalendarz','Play Store|Sklep Play'):
    for n in re.findall(r'<node[^>]*>',x):
        if re.search(r'content-desc="(%s)"'%w,n): a=list(map(int,re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups())); o.append(((a[0]+a[2])//2,(a[1]+a[3])//2)); break
if len(o)>1: print(*o[0],*o[1])
PY
read a b c d < poz.txt; if [ -n "$d" ]; then adb shell input draganddrop $a $b $c $d 1800; sleep 2; shot 10-nowy-folder; pref | grep -q 'quot;n&quot;:&quot;Folder' && ok "przeciągnięcie tworzy folder" || no "przeciąganie"; else no "nie ma czego przeciągnąć"; fi
echo "--- motywy"; i=0
for s in "0 1" "1 1" "2 2" "3 1" "4 2" "5 1" "0 2"; do set -- $s; i=$((i+1)); adb shell am force-stop $P; adb shell "run-as $P sed -i -E -e 's#<int name=\"(skin|mode|wall)\"[^>]*>##g' -e 's#</map>#<int name=\"skin\" value=\"$1\" /><int name=\"mode\" value=\"$2\" /><int name=\"wall\" value=\"4\" /></map>#' shared_prefs/launcher.xml"; go; shot 20-motyw-$i; [ $i = 1 -o $i = 4 -o $i = 7 ] && { t "Menu Start"; sleep 1; shot 21-menu-$i; key 4; t "Ustawienia launchera"; sleep 1; shot 22a-menu-$i; t "Ustawienia launchera"; sleep 1; shot 22-ustawienia-$i; [ $i = 1 ] && { t "Ocean"; sleep 4; shot 23-po-zmianie; jest "Zachód słońca" && ok "zmiana motywu, ustawienia zostają" || no "zmiana motywu"; }; key 4; }; done
echo "--- menu ustawień"; go; t "Ustawienia launchera"; t "Wygląd"; sleep 4; pref | grep -q 'name="mode" value="0"' && ok "wygląd jednym przyciskiem" || no "wygląd"; t "Ustawienia launchera"; t "Język"; sleep 1; shot 29-jezyki; jest "Deutsch" && ok "lista języków" || no "lista języków"; key 4
echo "--- widżet"; go; t "Ustawienia launchera"; t "Ustawienia launchera"; sleep 1; t "Dodaj widżet"; sleep 1; shot 30-lista-widzetow; python3 tests/stuk.py "*Digital clock|Clock: Digital|Calendar: *|Google: *|Zegar*|Clock*|Chrome: *" ; sleep 2; shot 31-zgoda; python3 tests/stuk.py "Create|CREATE|Utwórz"; sleep 3; python3 tests/stuk.py "Done|Save|Gotowe"; sleep 2; shot 32-widzet
adb shell run-as $P cat shared_prefs/device.xml | grep -q 'name="widgets">[0-9]' && ok "widżet na ekranie" || no "widżet"
echo "--- kropki"; adb shell cmd notification allow_listener $P/$P.phone.Dots; sleep 2; adb shell cmd notification post -t Proba tag1 tresc > /dev/null; sleep 2; go; adb logcat -d | grep -i 'Dots' | tail -2; shot 33-kropki
adb shell dumpsys notification | grep -q "phone.Dots" && ok "usługa kropek działa" || no "usługa kropek"
echo "--- PIN"; go; t "Ustawienia launchera"; t "Ustawienia launchera"; sleep 1; adb shell input swipe 500 1800 500 900 300; sleep 1; t "Blokada PIN"; sleep 1; t "Ustaw PIN|USTAW PIN"; for k in 1 2; do sleep 1; for c in 8 9 10 11; do adb shell input keyevent $c; done; done; sleep 2; pref | grep -q 'name="pin"' && ok "PIN ustawiony" || no "PIN"; key 4; go; t "Ustawienia launchera"; sleep 1; sleep 1; jest "Podaj PIN" && ok "ustawienia za PIN-em" || no "ustawienia bez PIN-u"; shot 34-pin; key 4
rodzaj(){ adb shell am force-stop $P; adb shell "run-as $P sed -i -E -e 's#<string name=\"kind\">[A-Z]*</string>##' -e 's#</map>#<string name=\"kind\">$1</string></map>#' shared_prefs/device.xml"; go; }
echo "--- zmiana rodzaju"; rodzaj CAR; sleep 2; shot 40-samochod-na-telefonie; jest "Dwie aplikacje" && ok "ekran samochodu" || no "ekran samochodu"; rodzaj TV; shot 41-telewizor-na-telefonie; jest "Narzędzia" && ok "ekran telewizora" || no "ekran telewizora"; rodzaj PHONE; python3 tests/stuk.py "Menu Start" && ok "powrót na ekran telefonu" || no "powrót na telefon"; key 4
adb shell wm size 1600x2560; adb shell wm density 320; sleep 3; go; shot 42-tablet; adb shell wm size reset; adb shell wm density reset; sleep 2
adb logcat -d -s Launcher | tail -12
adb logcat -d | grep -A18 'FATAL EXCEPTION' | grep -A18 "$P" && no "awaria" || ok "bez awarii"
echo "--- tapety z internetu"; adb shell am force-stop $P; adb shell "run-as $P sed -i -E 's#<int name=\"wall\"[^>]*>##g' shared_prefs/launcher.xml"; adb shell svc wifi enable; go; for i in $(seq 40); do n=$(adb shell run-as $P ls files/wall 2>/dev/null | grep -c '^p.*jpg'); [ "$n" -ge 1 ] && break; sleep 3; done; [ "${n:-0}" -ge 1 ] && ok "tapety: $n" || echo "INFO tapety się nie pobrały (emulator na karcie SIM?)"; sleep 4; shot 43-zdjecie; adb logcat -d -s Launcher | tail -4
echo "--- plik wydania"; adb uninstall $P > /dev/null; adb install -r t.apk | tail -1; adb shell am start -W -n $P/.HomeActivity | grep TotalTime; sleep 5; shot 50-wydanie; python3 tests/stuk.py "Later"; sleep 1; python3 tests/stuk.py "Start menu" && ok "wydanie: menu Start" || no "wydanie: menu Start"; sleep 1; shot 51-wydanie-menu
adb logcat -d | grep -A18 'FATAL EXCEPTION' | grep -A18 "$P" && no "awaria wydania" || ok "wydanie bez awarii"; adb shell dumpsys meminfo $P | grep -m1 'TOTAL PSS'
exit $bad

# Próba aktualizacji: źródło z emulator.sh i zgodnosc.sh (ok, no, P, S). Zostawia zainstalowane to wydanie.
V=$(python3 -c "import json;print(json.load(open('wersja.json'))['version'])")
ver(){ adb shell dumpsys package $P | grep -m1 versionName | sed 's/.*=//' | tr -d '\r'; }
logi(){ adb logcat -d -s Launcher | grep -E 'aktualizacja|instalator' | tail -4; }
# uiautomator bywa ślepy na Androidzie 9: wtedy pilotem, w prawo i OK (przycisk zgody jest tam po prawej)
prawy(){ for k in 22 22 22 23; do adb shell input keyevent $k; sleep .5; done; }
zgoda(){ adb shell appops set $P REQUEST_INSTALL_PACKAGES allow 2>/dev/null; adb shell settings put secure install_non_market_apps 1 2>/dev/null; adb shell settings put global install_non_market_apps 1 2>/dev/null; }
stary(){ # poprzednia próba mogła właśnie kończyć instalowanie nowszej wersji, wtedy jeszcze raz
  for n in 1 2 3; do adb shell am force-stop $P; adb uninstall $P > /dev/null; adb install -r $1 2>&1 | tail -3 | grep -m1 Success && break; sleep 5; done; [ -n "$2" ] && zgoda; adb logcat -c; adb shell am start -W -n $P/.HomeActivity > /dev/null; sleep 8; python3 tests/stuk.py "Later|LATER"; sleep 1; }
echo "--- aktualizacja: prawdziwy GitHub"; stary a0.apk zgoda
python3 tests/stuk.py --jest "0.0.1" && ok "pytanie o nową wersję" || no "brak pytania o nową wersję"; adb exec-out screencap -p > $S/${N:-api}-nowa-wersja.png
python3 tests/stuk.py "Update|UPDATE"; for i in $(seq 20); do adb logcat -d -s Launcher | grep -q "suma zgodna" && break; sleep 2; done
adb logcat -d -s Launcher | grep -q "suma zgodna" && ok "pobranie z GitHuba" || no "pobranie z GitHuba"; logi
echo "--- aktualizacja: od pytania do nowej wersji"; python3 tests/serwer.py t.apk $V 2> serwer.txt & SV=$!; sleep 1; stary a1.apk
adb shell settings put secure enabled_accessibility_services $P/$P.HomeKey; adb shell settings put secure accessibility_enabled 1; sleep 3
python3 tests/stuk.py "Update|UPDATE" || prawy
if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -ge 26 ]; then # zgoda na instalowanie, tak jak na telewizorze użytkownika
  sleep 1; adb exec-out screencap -p > $S/${N:-api}-zgoda.png; python3 tests/stuk.py "OK" || prawy; sleep 4; echo "ekran zgody: $(top)"; adb exec-out screencap -p > $S/${N:-api}-ekran-zgody.png
  adb shell appops set $P REQUEST_INSTALL_PACKAGES allow; sleep 1; top | grep -q $P/ || adb shell input keyevent KEYCODE_BACK; sleep 2; top | grep -qE "$P/.HomeActivity|nstaller" || adb shell am start -n $P/.HomeActivity > /dev/null
fi
sleep 6
if [ "$(ver)" != "$V" ]; then adb exec-out screencap -p > $S/${N:-api}-instalator.png; python3 tests/stuk.py "Install|INSTALL|Update|UPDATE" || prawy; fi
for i in $(seq 15); do [ "$(ver)" = "$V" ] && break; sleep 2; done; sleep 5
[ "$(ver)" = "$V" ] && ok "zaktualizowany do $V" || { no "nadal $(ver)"; adb logcat -d | grep -E "START u0|Launcher:" | cut -c1-250 | tail -25; }
top | grep -q "$P/.HomeActivity" && ok "po aktualizacji wraca ekran główny" || no "po aktualizacji: $(top)"; adb shell settings put secure enabled_accessibility_services '""'; logi; echo "po aktualizacji: $(top)"; adb exec-out screencap -p > $S/${N:-api}-po-aktualizacji.png; kill $SV

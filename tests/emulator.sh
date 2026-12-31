#!/bin/bash
# Próba na emulatorze z ekranem jak w radiu: ekran główny i podział ekranu trzema sposobami.
P=io.github.jkusa87art.carlauncher; S=shots; mkdir -p $S; bad=0
ok(){ echo "OK   $1"; }; no(){ echo "BŁĄD $1"; bad=1; }
shot(){ adb exec-out screencap -p > $S/$1.png; }
adb shell settings put global hide_error_dialogs 1
adb shell wm size 1920x720; adb shell wm density 200; adb shell settings put system accelerometer_rotation 0; sleep 4
echo "Android $(adb shell getprop ro.build.version.release), $(adb shell wm size | tail -1)"
for r in Radio-by-Paker/Radio Video-by-Paker/Video; do curl -fsSL -o a.apk https://github.com/jkusa87-art/${r%/*}/releases/latest/download/${r#*/}-Android.apk && adb install -r -g a.apk | tail -1; done
adb install -r android/app/build/outputs/apk/debug/app-debug.apk | tail -1
adb shell pm grant io.github.jkusa87art.radio android.permission.POST_NOTIFICATIONS 2>/dev/null
main(){ adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$1" | tail -1 | tr -d '\r' | sed -E 's#^([^/]+)/\.#\1/\1.#'; }
R=$(main io.github.jkusa87art.radio); V=$(main io.github.jkusa87art.video); M=$(main com.google.android.apps.maps); C=$(main com.android.chrome); T=$(main com.android.settings)
echo "radio=$R wideo=$V mapy=$M chrome=$C"; case "$M" in *apps.maps/*) L=$M;; *) L=$T; echo "INFO brak Map w obrazie, po lewej Ustawienia";; esac
home(){ adb shell am start -W -n $P/.HomeActivity "$@" > /dev/null; }
# strona: położenie widocznego okna aplikacji
side(){ adb shell dumpsys activity activities > d.txt; python3 - "$1" <<'PY'
import re,sys
t=open('d.txt',encoding='utf8',errors='replace').read(); p=sys.argv[1]; out='brak'
for b in re.split(r'\n\s+\* Task\{',t)[1:]:
    h=b.split('\n',1)[0]
    if p not in b[:3000] or 'visible=true' not in h: continue
    m=re.search(r'mode=([\w-]+)',h); r=re.search(r'mBounds=Rect\((-?\d+), (-?\d+) - (-?\d+), (-?\d+)\)',b) or re.search(r'bounds=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]',b)
    if r:
        x,y,X,Y=map(int,r.groups()); out='pełny' if X-x>1500 or X-x==0 else ('lewa' if x<300 else 'prawa'); break
print(out)
PY
}
check(){ local a b; a=$(side ${2%%/*}); b=$(side ${3%%/*}); [ "$a" = lewa ] && [ "$b" = prawa ] && ok "$1: $a/$b" || no "$1: lewa aplikacja=$a, prawa=$b"; }
home; sleep 6; shot 1-ekran
adb shell cmd package set-home-activity $P/.HomeActivity | tail -1
for w in 1 2 3; do
  adb shell am force-stop ${L%%/*}; adb shell am force-stop ${R%%/*}; adb shell am force-stop ${V%%/*}
  home --es set "'$L|$R'" --ei way $w; sleep 9; shot 2-sposob$w-pierwszy; check "sposób $w, pierwszy zestaw" $L $R
  adb shell input keyevent 3; sleep 3; shot 3-sposob$w-home
  home --es set "'$L|$V'" --ei way $w; sleep 9; shot 4-sposob$w-zmiana; check "sposób $w, zmiana prawej strony" $L $V
  adb shell input keyevent 3; sleep 2; home --es set "'$L|$V'" --ei way $w; sleep 7; check "sposób $w, ten sam zestaw jeszcze raz" $L $V
  adb shell input keyevent 3; sleep 2; home --es set "'$R|$L'" --ei way $w; sleep 7; shot 5-sposob$w-zamiana; check "sposób $w, zamienione strony" $R $L
  adb shell input keyevent 3; sleep 2
done
adb shell input keyevent 3; sleep 3; shot 6-wznow
adb shell input tap 170 640; sleep 2; shot 7-ustawienia; adb shell input keyevent 4
adb logcat -d | grep -A14 'FATAL EXCEPTION' | grep -A14 $P && no "awaria" || ok "bez awarii"
adb logcat -d -s CarLauncher | tail -30; adb logcat -d | grep -i 'Background activity start' | tail -5
echo "--- plik wydania"; adb uninstall $P > /dev/null
bt=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1); keytool -genkeypair -keystore k.jks -storepass proba1 -keypass proba1 -alias a -dname CN=proba -keyalg RSA -validity 30 2>/dev/null
$bt/apksigner sign --ks k.jks --ks-pass pass:proba1 --out r.apk android/app/build/outputs/apk/release/app-release-unsigned.apk; adb install r.apk | tail -1
adb shell am start -W -n $P/.HomeActivity | grep TotalTime; sleep 5; shot 8-wydanie; adb shell pidof $P > /dev/null && ok "wydanie działa" || no "wydanie nie działa"; adb shell dumpsys meminfo $P | grep -m1 'TOTAL PSS'
exit $bad

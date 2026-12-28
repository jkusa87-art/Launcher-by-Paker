#!/bin/bash
# Pliki do próby aktualizacji, podpisane tym samym próbnym kluczem: t.apk (to wydanie), a0.apk (0.0.1, prawdziwy GitHub), a1.apk (0.0.1, tests/serwer.py)
set -e
bt=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1); out=android/app/build/outputs/apk/release/app-release-unsigned.apk
[ -f t.jks ] || keytool -genkeypair -keystore t.jks -storepass proba123 -alias t -dname CN=t -keyalg RSA -validity 9
one(){ (cd android && gradle assembleRelease --no-daemon -q "${@:2}"); "$bt/apksigner" sign --ks t.jks --ks-pass pass:proba123 --out "$1" $out; }
one a0.apk -PtestVersion=0.0.1; one a1.apk -PtestVersion=0.0.1 -PupdateUrl=http://10.0.2.2:8099; one t.apk

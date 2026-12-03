#!/usr/bin/env bash
# Emülatörde uygulamayı açar, Balıkesir merkezine sahte konum verir ve ekran görüntüleri alır.
set -x
PKG=com.enes.parkbul
OUT=screenshots
mkdir -p $OUT
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION
adb shell pm grant $PKG android.permission.ACCESS_COARSE_LOCATION
adb shell settings put secure location_mode 3
adb shell cmd location set-location-enabled true || true
for i in 1 2 3; do adb emu geo fix 27.8826 39.6484; sleep 2; done
adb logcat -c

shot() { adb exec-out screencap -p > "$OUT/$1.png"; }

adb shell am start -n $PKG/.MainActivity
sleep 8; adb emu geo fix 27.8826 39.6484
sleep 30
shot 1-kesfet

adb shell input swipe 540 1800 540 700 400
sleep 3
shot 2-kesfet-liste

adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity --ei tab 1
sleep 40
shot 3-harita

adb shell cmd uimode night yes
adb shell am force-stop $PKG
adb shell am start -n $PKG/.MainActivity
sleep 35
shot 4-kesfet-koyu
adb shell cmd uimode night no

adb logcat -d -v time > $OUT/logcat.txt
grep -E "AndroidRuntime|FATAL|parkbul" $OUT/logcat.txt | tail -50 || true
ls -la $OUT

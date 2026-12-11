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
start() { adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity "$@"; }

adb shell settings put global hide_error_dialogs 1 || true
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS || true
start
sleep 8; adb emu geo fix 27.8826 39.6484
sleep 35
shot 1-ana-ekran
adb shell input swipe 540 1800 540 600 400
sleep 3
shot 2-ana-ekran-alt
adb shell input swipe 540 1800 540 400 400
sleep 3
shot 2b-tum-kategoriler

start --es map RESTAURANT
sleep 45
shot 8-harita-restoran
adb shell input tap 540 1350
sleep 3
shot 8b-harita-dokunma
start --es map STATIONERY
sleep 45
shot 9-harita-kirtasiye
start --es category BAKERY
sleep 40
shot 10-firin

start --es category CAFE
sleep 40
shot 3-kafe
adb shell input swipe 540 1800 540 900 400
sleep 3
adb shell input tap 400 1400
sleep 3
shot 4-detay
adb shell input keyevent KEYCODE_BACK
sleep 1

start --es category PHARMACY
sleep 40
shot 5-eczane

adb shell cmd uimode night yes
start
sleep 40
shot 6-ana-ekran-koyu
start --es category RESTAURANT
sleep 40
shot 7-restoran-koyu
adb shell cmd uimode night no

adb logcat -d -v time > $OUT/logcat.txt
grep -E "AndroidRuntime|FATAL|parkbul" $OUT/logcat.txt | tail -50 || true
ls -la $OUT

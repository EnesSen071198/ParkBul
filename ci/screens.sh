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

start
sleep 8; adb emu geo fix 27.8826 39.6484
sleep 30
shot 1-park

adb shell input swipe 540 1800 540 900 400
sleep 3
shot 2-park-liste
# Listedeki bir yere dokun: detay sayfası
adb shell input tap 400 1500
sleep 3
shot 3-detay
adb shell input keyevent KEYCODE_BACK
sleep 1

# Hızlı kategori geçişi testi: art arda çiplere dokun, en sonda Restoran seçili kalsın.
start
sleep 25
for x in 372 636 920 372 636 920 636; do adb shell input tap $x 886; sleep 0.4; done
sleep 30
shot 4a-hizli-gecis-restoran

start --es category CAFE
sleep 40
shot 4-kafe

start --es category PHARMACY
sleep 40
shot 5-eczane

adb shell cmd uimode night yes
start --es category RESTAURANT
sleep 40
shot 6-restoran-koyu
adb shell input swipe 540 1800 540 600 400
sleep 3
shot 7-koyu-liste
adb shell cmd uimode night no

adb logcat -d -v time > $OUT/logcat.txt
grep -E "AndroidRuntime|FATAL|parkbul" $OUT/logcat.txt | tail -50 || true
ls -la $OUT

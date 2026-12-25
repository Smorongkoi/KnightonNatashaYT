#!/usr/bin/env bash
# รันใน CI: ติดตั้ง ทดสอบ และเก็บภาพหน้าจอ
set -u
mkdir -p emulator-out
PKG=com.knightonnatasha.yt
adb install -r app/build/outputs/apk/car/debug/app-car-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/car/debug/app-car-debug-androidTest.apk || exit 1
adb logcat -c
T=$PKG.CarDisplayTest
R=$PKG.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e notClass $T#youtubeSnapshot $R | tee emulator-out/result.txt
# เก็บหลักฐานเท่านั้น ผลขึ้นกับ YouTube จึงไม่ใช้ตัดสินผ่าน/ตก
adb shell am instrument -w -e class $T#youtubeSnapshot $R | tee emulator-out/youtube.txt
adb pull /sdcard/Android/data/$PKG/files/shots emulator-out/ || true

adb shell am start -W -n $PKG/.MainActivity
sleep 4; adb exec-out screencap -p > emulator-out/phone.png
adb install -r app/build/outputs/apk/parked/debug/app-parked-debug.apk || exit 1
adb install -r app/build/outputs/apk/androidTest/parked/debug/app-parked-debug-androidTest.apk || exit 1
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell am instrument -w -e class $PKG.ParkedTest $PKG.parked.test/androidx.test.runner.AndroidJUnitRunner | tee emulator-out/parked.txt
adb pull /sdcard/Android/data/$PKG.parked/files/shots emulator-out/parked-shots || true
adb shell am start -W -n $PKG.parked/$PKG.CarActivity
sleep 5; adb exec-out screencap -p > emulator-out/parked.png
adb logcat -d > emulator-out/logcat.txt
grep KNTEST emulator-out/logcat.txt
grep -A20 "FATAL EXCEPTION" emulator-out/logcat.txt && exit 1
grep -q "^OK (" emulator-out/result.txt && grep -q "^OK (" emulator-out/parked.txt

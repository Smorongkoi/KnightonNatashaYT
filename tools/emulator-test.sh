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

# กดปุ่ม "ติดตั้งให้ขึ้นจอรถ" จริง แล้วยืนยันในตัวติดตั้งของระบบ
tap() { # $1 = regex ของ node ที่จะแตะ
  for _ in $(seq 15); do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    b=$(adb exec-out cat /sdcard/ui.xml | tr '>' '\n' | grep -E "$1" | grep -oE 'bounds="[^"]*"' | head -1 | tr -c '0-9\n' ' ')
    if [ -n "$b" ]; then set -- $b; adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)); return 0; fi
    sleep 1
  done
  echo "ไม่พบ: $1"; return 1
}
installer() { adb shell dumpsys package $PKG | grep -m1 -i installerPackageName; }
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
echo "before: $(installer)" | tee emulator-out/reinstall.txt
tap 'text="ติดตั้งให้ขึ้นจอรถ"' || REINSTALL=fail
sleep 3; adb exec-out screencap -p > emulator-out/installer.png
tap 'resource-id="android:id/button1"' || REINSTALL=fail
for _ in $(seq 20); do installer | grep -q com.android.vending && break; sleep 1; done
echo "after: $(installer)" | tee -a emulator-out/reinstall.txt
adb shell am start -W -n $PKG/.MainActivity; sleep 3
adb exec-out screencap -p > emulator-out/phone-after.png

adb install -r app/build/outputs/apk/parked/debug/app-parked-debug.apk || exit 1
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
adb shell am start -W -n $PKG.parked/$PKG.BrowserActivity
sleep 5; adb exec-out screencap -p > emulator-out/parked.png
adb logcat -d > emulator-out/logcat.txt
grep KNTEST emulator-out/logcat.txt
grep -A20 "FATAL EXCEPTION" emulator-out/logcat.txt && exit 1
grep "after:.*com.android.vending" emulator-out/reinstall.txt || exit 1
grep -q "^OK (" emulator-out/result.txt

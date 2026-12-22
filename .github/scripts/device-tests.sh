#!/usr/bin/env bash
# Runs inside the CI emulator: instrumented tests, then a launch check of the optimised (R8) test build.
set -u
mkdir -p device-output
status=0

./gradlew connectedDebugAndroidTest --stacktrace || status=1
python3 .github/scripts/annotate.py "app/build/outputs/androidTest-results/**/*.xml"

echo "::notice title=NAV::$(adb logcat -d -s HHNAV:W | grep -B30 -A3 'round' | tail -45 | sed -E 's/^.{6}//; s/ +[0-9]+ +[0-9]+ W HHNAV *:/ /' | tr '\n' ';' | cut -c1-3500)"
adb logcat -c
adb install -r app/build/outputs/apk/phone/app-phone.apk || status=1
adb shell am start -W -n com.hardhatdiary.app/com.example.sitelog.MainActivity || status=1
sleep 15
if ! adb shell pidof com.hardhatdiary.app >/dev/null; then
  echo "::error title=Optimised build::The R8 build is not running 15 seconds after launch"
  status=1
fi
adb logcat -d -b crash > device-output/crash.txt
if grep -q "com.hardhatdiary.app" device-output/crash.txt; then
  echo "::error title=Optimised build crash::$(grep -m1 -A6 'FATAL EXCEPTION' device-output/crash.txt | tr '\n' ' ' | cut -c1-900)"
  status=1
else
  echo "::notice title=Optimised build::Launched and still running"
fi
adb exec-out screencap -p > device-output/first-screen.png
exit $status

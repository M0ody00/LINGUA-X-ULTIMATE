#!/usr/bin/env bash
set -Eeuo pipefail
apk=${1:?Path to verified candidate APK}
serial=${ANDROID_SERIAL:-emulator-5554}
adb=(adb -s "$serial")
out=${SMOKE_OUTPUT:-smoke-evidence}
mkdir -p "$out"
timeout 300 "${adb[@]}" wait-for-device
deadline=$((SECONDS+240))
while [[ $("${adb[@]}" shell getprop sys.boot_completed | tr -d '\r') != 1 ]]; do
  (( SECONDS < deadline )) || { echo 'Emulator did not finish booting'; exit 1; }
  sleep 3
done
"${adb[@]}" shell input keyevent 82 || true
"${adb[@]}" install -t "$apk"
"${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/start.txt"
grep -q 'Status: ok' "$out/start.txt"
for _ in {1..15}; do
  "${adb[@]}" shell uiautomator dump /sdcard/linguax-smoke.xml >/dev/null 2>&1 || true
  "${adb[@]}" pull /sdcard/linguax-smoke.xml "$out/window.xml" >/dev/null 2>&1 || true
  if [[ -s "$out/window.xml" ]] && grep -Eq 'أكاديمية العالم|افتح الخطة التعليمية' "$out/window.xml"; then
    "${adb[@]}" shell pm list packages com.linguax.app > "$out/package.txt"
    "${adb[@]}" shell getprop ro.build.version.sdk > "$out/android-api.txt"
    echo 'PASS: installed, started, and loaded the offline academy home screen.'
    exit 0
  fi
  sleep 2
done
"${adb[@]}" logcat -d -b crash > "$out/crash.txt" || true
echo 'Academy home screen did not become accessible.'
exit 1

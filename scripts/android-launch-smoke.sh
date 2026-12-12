#!/usr/bin/env bash
set -Eeuo pipefail
apk=${1:?Path to verified candidate APK}
serial=${ANDROID_SERIAL:-emulator-5554}
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo 'Smoke requires a disposable local emulator.'; exit 1; }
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
# These commands only affect the disposable emulator, never a handset.
# Confirm there's no default network; the saved SIM preference can still be on.
if ! "${adb[@]}" shell cmd connectivity airplane-mode enable; then
  "${adb[@]}" shell settings put global airplane_mode_on 1
  "${adb[@]}" shell am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true
fi
"${adb[@]}" shell svc wifi disable
"${adb[@]}" shell svc data disable
for _ in {1..30}; do
  wifi=$("${adb[@]}" shell settings get global wifi_on | tr -d '\r')
  air=$("${adb[@]}" shell settings get global airplane_mode_on | tr -d '\r')
  "${adb[@]}" shell dumpsys connectivity > "$out/connectivity.txt"
  if [[ "$wifi" == 0 && "$air" == 1 ]] && grep -iqE 'Active default network:[[:space:]]*(none|null)([[:space:]]|$)' "$out/connectivity.txt"; then
    break
  fi
  sleep 1
done
printf 'wifi=%s\nairplane_mode=%s\n' "$wifi" "$air"
grep -i 'Active default network:' "$out/connectivity.txt" || true
[[ "$wifi" == 0 && "$air" == 1 ]] && grep -iqE 'Active default network:[[:space:]]*(none|null)([[:space:]]|$)' "$out/connectivity.txt" || exit 1
"${adb[@]}" install -t "$apk"
"${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/start.txt"
grep -q 'Status: ok' "$out/start.txt"
capture() {
  # Stream the small hierarchy. Never reuse stale XML from a previous screen.
  timeout 12 "${adb[@]}" shell uiautomator dump /sdcard/linguax-smoke.xml >/dev/null 2>&1 &&
    timeout 6 "${adb[@]}" exec-out cat /sdcard/linguax-smoke.xml > "$out/window.xml"
}

locate() {
  python3 - "$out/window.xml" "$1" "$2" "$3" "$height" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, target, match, action, height = sys.argv[1:]
height = int(height)
try:
    root = ET.parse(path).getroot()
except (ET.ParseError, OSError):
    sys.exit(1)
points = []
parents = {child: parent for parent in root.iter() for child in parent}
def in_picker_roots(node):
    while node in parents:
        node = parents[node]
        if node.get('resource-id', '').endswith(':id/roots_list'):
            return True
    return False
for node in root.iter("node"):
    labels = [re.sub(r"[\u061c\u200e\u200f\u202a-\u202e\u2066-\u2069]", "", node.get(k, "")).replace("\u2019", "\u0027").strip() for k in ("text", "content-desc")]
    if match == "picker-root" and not (node.get("resource-id") == "android:id/title" and in_picker_roots(node)):
        continue
    if not any((target == label if match == "exact" else target.casefold() == label.casefold() if match in ("exact-ci", "picker-root") else target in label) for label in labels):
        continue
    bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
    if len(bounds) == 4:
        a, b, c, d = bounds
        if c > a and d > b and (action != "tap" or (b+d)//2 < height*87//100):
            points.append(((c-a)*(d-b),(a+c)//2,(b+d)//2))
if not points:
    sys.exit(1)
_, x, y = min(points)
print(x, y)
PY
}

dimensions=$("${adb[@]}" shell wm size | tr -d '\r' | grep -Eo '[0-9]+x[0-9]+' | tail -1)
width=${dimensions%x*}
height=${dimensions#*x}

find_ui() {
  local goal=$1 mode=$2 action=$3 attempt xy x y
  for attempt in {1..10}; do
    if capture && xy=$(locate "$goal" "$mode" "$action"); then
      if [[ "$action" == tap || "$action" == tap-any ]]; then
        read -r x y <<< "$xy"
        "${adb[@]}" shell input tap "$x" "$y"
        sleep 1
      fi
      return 0
    fi
    if (( attempt >= 2 )); then
      "${adb[@]}" shell input swipe "$((width/2))" "$((height*75/100))" "$((width/2))" "$((height*36/100))" 330
    fi
    sleep 1
  done
  echo "Expected screen element not found: $goal" >&2
  python3 - "$out/window.xml" <<'PY_UI' || true
import sys, xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).getroot().iter("node"):
    label = (n.get("text") or n.get("content-desc") or "").strip()
    if label:
        print(label[:180])
PY_UI
  return 1
}

evidence() {
  "${adb[@]}" logcat -d -b crash > "$out/crash.txt" || true
  "${adb[@]}" exec-out screencap -p > "$out/failure.png" || true
}
trap evidence ERR
find_ui 'افتح درس الأوفلاين' exact tap
find_ui 'أكاديمية اللغات' contains check
find_ui 'التعارف وفعل' contains check
cp "$out/window.xml" "$out/lesson.xml"
find_ui 'are' exact tap
find_ui 'راجع القاعدة' contains check
find_ui 'am' exact tap
find_ui 'إجابة صحيحة' contains check
cp "$out/window.xml" "$out/answered.xml"
echo "Persistence phase: verify the completed lesson count before force-stop."
find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
cp "$out/window.xml" "$out/progress-before-restart.xml"
"${adb[@]}" shell am force-stop com.linguax.app
"${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/restart.txt"
grep -q 'Status: ok' "$out/restart.txt"
echo "Persistence phase: verify the same completed lesson count after restart."
find_ui 'افتح درس الأوفلاين' exact tap
find_ui 'أكاديمية اللغات' contains check
find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
cp "$out/window.xml" "$out/progress-after-restart.xml"
"${adb[@]}" shell getprop ro.build.version.sdk > "$out/android-api.txt"
echo 'PASS: completed a real lesson with Wi-Fi and mobile data off; progress survived force-stop and relaunch.'

# Exercise Android's real document picker only when explicitly selected in CI.
if [[ ${CHECK_ANDROID_BACKUP:-0} == 1 ]]; then
  picker() {
    for _ in {1..12}; do
      if capture && grep -Eq 'package="com\.(google\.)?android\.documentsui"' "$out/window.xml"; then
        return 0
      fi
      sleep 1
    done
    echo 'Android system document picker did not open.' >&2
    return 1
  }
  select_downloads() {
    find_ui 'Downloads' picker-root tap-any
    for _ in {1..10}; do
      if capture && ! locate 'Downloads' picker-root check >/dev/null; then
        return 0
      fi
      sleep 1
    done
    echo 'Downloads selection did not close the system picker navigation drawer.' >&2
    return 1
  }
  start_app() {
    local attempt poll reason
    for attempt in 1 2; do
      timeout 30 "${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/backup-start-$attempt.txt"
      grep -q 'Status: ok' "$out/backup-start-$attempt.txt" || return 1
      for poll in {1..6}; do
        if capture && grep -q 'package="com.linguax.app"' "$out/window.xml"; then
          return 0
        fi
        sleep 1
      done
      "${adb[@]}" shell dumpsys activity exit-info com.linguax.app > "$out/backup-exit-info-$attempt.txt" || true
      "${adb[@]}" logcat -d -b crash > "$out/backup-crash-$attempt.txt" || true
      reason=$(grep -Ei 'reason=.*(CRASH|ANR|INITIALIZATION_FAILURE)|Process: com\.linguax\.app' "$out/backup-exit-info-$attempt.txt" "$out/backup-crash-$attempt.txt" || true)
      if [[ -n "$reason" ]]; then
        echo "$reason" >&2
        echo 'Android reported an app crash, startup failure, or ANR; not retrying.' >&2
        return 1
      fi
      # A late package-manager transition can leave the launcher visible after
      # clearing disposable app data even though am start printed Status: ok.
      if (( attempt == 1 )) && grep -Eq 'package="com\.(google\.)?android\.[^"]*launcher[^"]*"' "$out/window.xml"; then
        echo 'Launcher stayed in foreground after app reset; requesting launch once more.'
      else
        break
      fi
    done
    echo 'The app never reached the foreground after clearing test data.' >&2
    return 1
  }

  # The academy can be scrolled past the header; the bottom nav stays visible.
  echo 'Backup phase: set a preference and export through the Android picker.'
  find_ui '⚙ الإعدادات' exact tap-any
  find_ui 'داكن' exact tap
  find_ui 'فاتح' exact tap
  find_ui 'فاتح' exact check
  find_ui 'تصدير نسخة احتياطية' exact tap
  picker
  find_ui 'Show roots' exact-ci tap-any
  select_downloads
  find_ui 'Save' exact-ci tap-any
  found=0
  for _ in {1..20}; do
    if "${adb[@]}" shell -T cat /sdcard/Download/linguax-backup.json > "$out/backup-fixture.json" 2>"$out/backup-read-error.txt" &&
       [[ -s "$out/backup-fixture.json" ]] &&
       python3 -c 'import json,sys; p=json.load(open(sys.argv[1])); assert (p["format"], p["version"], p["state"]["theme"], p["courseProgress"]["en:A1:0"]) == ("linguax-backup", 2, "light", True)' "$out/backup-fixture.json"; then
      found=1
      break
    fi
    sleep 1
  done
  if [[ $found != 1 ]]; then
    cat "$out/backup-read-error.txt" >&2
    echo "The Android picker did not produce the expected backup in Downloads." >&2
    false
  fi

  echo 'Backup phase: clear test app storage and verify no prior progress.'
  # Only clear the disposable emulator's synthetic test app state.
  "${adb[@]}" shell pm clear com.linguax.app | tee "$out/backup-clear.txt"
  grep -q '^Success' "$out/backup-clear.txt"
  start_app
  find_ui 'افتح درس الأوفلاين' exact tap
  find_ui '0 / 12 دروس أجبت عنها بشكل صحيح' contains check
  cp "$out/window.xml" "$out/backup-clean.xml"
  echo 'Backup phase: restore through the Android picker and check restored data.'
  find_ui '⚙ الإعدادات' exact tap-any
  find_ui 'استعادة نسخة احتياطية' exact tap
  picker
  find_ui 'Show roots' exact-ci tap-any
  select_downloads
  find_ui 'linguax-backup.json' exact-ci tap-any
  find_ui 'افتح درس الأوفلاين' exact tap
  find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
  cp "$out/window.xml" "$out/backup-restored-progress.xml"
  find_ui '⚙ الإعدادات' exact tap-any
  find_ui 'فاتح' exact check
  cp "$out/window.xml" "$out/backup-restored-settings.xml"
  echo 'PASS: system picker exported fixture; clean app data was confirmed; importing the file restored lesson progress and theme.'

  # Reuse the synthetic DocumentsUI entry created above, not a handset or a real backup.
  echo 'Backup phase: import the real-format public-preview fixture.'
  legacy="tests/fixtures/public-v1.3-preview-backup.json"
  test -s "$legacy"
  "${adb[@]}" push "$legacy" /sdcard/Download/linguax-backup.json
  "${adb[@]}" shell -T cat /sdcard/Download/linguax-backup.json > "$out/legacy-picker-input.json"
  cmp "$legacy" "$out/legacy-picker-input.json"
  find_ui 'استعادة نسخة احتياطية' exact tap
  picker
  find_ui 'Show roots' exact-ci tap-any
  select_downloads
  find_ui 'linguax-backup.json' exact-ci tap-any
  find_ui 'ما بيحتويش على تقدّم الأكاديمية' contains check
  cp "$out/window.xml" "$out/legacy-picker-notice.xml"
  find_ui 'OK' exact-ci tap-any
  find_ui '15 دقيقة يوميًا' contains check
  find_ui '1 / 48 عبارة في المراجعة' contains check
  cp "$out/window.xml" "$out/legacy-picker-restored-phrases.xml"
  echo 'Legacy import confirmed: notice displayed; phrase count and daily time restored.'
  # The phrase card is lower on Home. Reopen Home with its fixed bottom
  # control to return to the top where the academy shortcut is visible.
  find_ui '⌂ الرئيسية' exact tap-any
  find_ui 'افتح درس الأوفلاين' exact tap
  find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
  cp "$out/window.xml" "$out/legacy-picker-academy-preserved.xml"
  echo 'PASS: system picker imported the legacy fixture, explained what it cannot restore, and preserved existing academy progress.'

  echo 'Pronunciation phase: verify the real Android microphone-denial flow.'
  # The legacy fixture independently set the current phrase language to English.
  find_ui '⌂ الرئيسية' exact tap-any
  # Android WebView exposes the tile title and subtitle as one label.
  find_ui 'تحليل صوتي قياسات إشارة' contains tap
  find_ui 'توقيت أصوات الإنجليزية' exact check
  find_ui 'سجل وحلّل الأصوات' exact tap
  find_ui "Don't allow" exact-ci check
  grep -Eq 'package="com\.(google\.)?android\.permissioncontroller"' "$out/window.xml"
  cp "$out/window.xml" "$out/microphone-permission-prompt.xml"
  find_ui "Don't allow" exact-ci tap-any
  find_ui 'تم رفض إذن الميكروفون' exact check
  cp "$out/window.xml" "$out/microphone-denied.xml"
  "${adb[@]}" shell dumpsys package com.linguax.app > "$out/microphone-package-permissions.txt"
  grep -Eq 'android\.permission\.RECORD_AUDIO: granted=false' "$out/microphone-package-permissions.txt"
  find_ui '⌂ الرئيسية' exact tap-any
  find_ui 'افتح درس الأوفلاين' exact tap
  find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
  echo 'PASS: refusing the system microphone prompt showed Arabic feedback; the app stayed usable and retained the completed lesson.'
fi

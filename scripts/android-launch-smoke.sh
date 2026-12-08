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
"${adb[@]}" shell svc wifi disable
"${adb[@]}" shell svc data disable
for _ in {1..20}; do
  wifi=$("${adb[@]}" shell settings get global wifi_on | tr -d '\r')
  data=$("${adb[@]}" shell settings get global mobile_data | tr -d '\r')
  [[ "$wifi" == 0 && "$data" == 0 ]] && break
  sleep 1
done
printf 'wifi=%s\nmobile_data=%s\n' "$wifi" "$data" | tee "$out/connectivity.txt"
[[ "$wifi" == 0 && "$data" == 0 ]]
"${adb[@]}" install -t "$apk"
"${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/start.txt"
grep -q 'Status: ok' "$out/start.txt"
capture() {
  # Stream the small hierarchy. Never reuse stale XML from a previous screen.
  timeout 12 "${adb[@]}" shell uiautomator dump /sdcard/linguax-smoke.xml >/dev/null 2>&1 &&
    timeout 6 "${adb[@]}" exec-out cat /sdcard/linguax-smoke.xml > "$out/window.xml"
}

locate() {
  python3 - "$out/window.xml" "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, target, match = sys.argv[1:]
try:
    root = ET.parse(path).getroot()
except (ET.ParseError, OSError):
    sys.exit(1)
points = []
for node in root.iter("node"):
    labels = [node.get(k, "").strip() for k in ("text", "content-desc")]
    if not any(target == label if match == "exact" else target in label for label in labels):
        continue
    bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
    if len(bounds) == 4:
        a, b, c, d = bounds
        if c > a and d > b:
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
    if capture && xy=$(locate "$goal" "$mode"); then
      if [[ "$action" == tap ]]; then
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
  return 1
}

evidence() {
  "${adb[@]}" logcat -d -b crash > "$out/crash.txt" || true
  "${adb[@]}" exec-out screencap -p > "$out/failure.png" || true
}
trap evidence ERR
find_ui 'مسار CEFR' contains tap
find_ui 'التعارف وفعل be' exact check
cp "$out/window.xml" "$out/lesson.xml"
find_ui 'are' exact tap
find_ui 'راجع القاعدة' contains check
find_ui 'am' exact tap
find_ui 'إجابة صحيحة' contains check
cp "$out/window.xml" "$out/answered.xml"
"${adb[@]}" shell am force-stop com.linguax.app
"${adb[@]}" shell am start -W -n com.linguax.app/.MainActivity | tee "$out/restart.txt"
grep -q 'Status: ok' "$out/restart.txt"
find_ui 'مسار CEFR' contains tap
find_ui '1 / 12 دروس أجبت عنها بشكل صحيح' contains check
cp "$out/window.xml" "$out/progress-after-restart.xml"
"${adb[@]}" shell getprop ro.build.version.sdk > "$out/android-api.txt"
echo 'PASS: completed a real lesson with Wi-Fi and mobile data off; progress survived force-stop and relaunch.'

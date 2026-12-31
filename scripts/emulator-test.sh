#!/usr/bin/env bash
# Installs the app on the connected device, fills the device with sample files and runs the device tests.
# Usage: scripts/emulator-test.sh <folder with the APKs> <folder for results>
set -euo pipefail

apks=$1
results=$2
app=io.github.byzz2077.wizdroid
mkdir -p "$results"

adb wait-for-device
adb install -r -g "$(find "$apks" -name 'app-debug.apk')"
adb install -r -g "$(find "$apks" -name 'app-debug-androidTest.apk')"
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0

adb shell am start -W -n "$app/.ui.MainActivity"
sleep 3
adb exec-out screencap -p > "$results/0-setup.png"
adb shell am force-stop "$app"

adb shell appops set "$app" MANAGE_EXTERNAL_STORAGE allow
adb shell appops set "$app" GET_USAGE_STATS allow

adb shell 'sh -s' <<'DEVICE'
cd /sdcard
file() { mkdir -p "$(dirname "$1")"; dd if=/dev/zero of="$1" bs=1024 count="$2" 2>/dev/null; }
file Movies/Holiday.mp4 420000
file Movies/Concert.mkv 260000
file Download/system-image.iso 310000
file Download/backup.zip 140000
file Download/manual.pdf 24000
file "Download/Old phone/photos.tar" 90000
i=1; while [ $i -le 14 ]; do file "DCIM/Camera/VID_$i.mp4" $((9000 + i * i * 260)); i=$((i + 1)); done
i=1; while [ $i -le 160 ]; do file "DCIM/Camera/IMG_$i.jpg" $((900 + (i * 7919) % 4200)); i=$((i + 1)); done
i=1; while [ $i -le 60 ]; do file "Pictures/Screenshots/Screenshot_$i.png" $((300 + (i * 104729) % 1400)); i=$((i + 1)); done
i=1; while [ $i -le 24 ]; do file "Music/Album/Track $i.flac" $((14000 + (i * 7907) % 16000)); i=$((i + 1)); done
i=1; while [ $i -le 30 ]; do file "Documents/Notes/$i.md" $((4 + i)); i=$((i + 1)); done
DEVICE

adb logcat -c
adb shell am instrument -w "$app.test/androidx.test.runner.AndroidJUnitRunner" | tee "$results/instrumentation.txt"
adb logcat -d > "$results/logcat.txt"
adb pull "/sdcard/Android/media/$app/shots/." "$results/" || true
grep -h 'WizDroid.*Scanned' "$results/logcat.txt" || true
grep -q '^OK (' "$results/instrumentation.txt"

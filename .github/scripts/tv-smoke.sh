#!/usr/bin/env bash
# Android TV emulator smoke test: install, navigate with the D-pad, screenshot each screen,
# fail on any crash. Usage: tv-smoke.sh <api-level>
set -uo pipefail
API="$1"
PKG=io.github.jqssun.airplay.fork
ACT=io.github.jqssun.airplay.MainActivity
OUT="screens"
mkdir -p "$OUT"

APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
adb wait-for-device
adb install -r -g "$APK" || exit 1
adb logcat -c

key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.6; done; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/api${API}-$1.png"; echo "shot $1"; }

adb shell am start -n "$PKG/$ACT"
shot 01-accueil 10

# top bar: settings is the right-most button
key KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
shot 02-focus-reglages 2
key KEYCODE_DPAD_CENTER
shot 03-reglages 4
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN
shot 04-reglages-bas 2
key KEYCODE_BACK
shot 05-retour-accueil 3

key KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_LEFT KEYCODE_DPAD_CENTER
shot 06-journaux 4
key KEYCODE_BACK

# now playing (debug-only demo session with a fake track)
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/$ACT" --ez demo true
shot 07-lecture 10
key KEYCODE_DPAD_RIGHT
shot 08-lecture-focus-suivant 2

# app switch while "playing": must not crash
key KEYCODE_HOME
sleep 3
adb shell am start -n "$PKG/$ACT"
shot 09-retour-lecture 5

adb logcat -d > "$OUT/api${API}-logcat.txt"
adb logcat -d -b crash > "$OUT/api${API}-crash.txt" || true
if grep -q "FATAL EXCEPTION" "$OUT/api${API}-logcat.txt" "$OUT/api${API}-crash.txt"; then
  echo "::error::Crash detected on API $API"
  grep -A30 "FATAL EXCEPTION" "$OUT/api${API}-logcat.txt" | head -60
  exit 1
fi
echo "No crash on API $API"

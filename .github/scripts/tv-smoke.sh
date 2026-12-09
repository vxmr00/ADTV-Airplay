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
boot_wait() { for _ in $(seq 1 90); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && return; sleep 2; done; }

# French UI like the real TV (best effort: needs a rootable emulator image)
if adb root >/dev/null 2>&1; then
  sleep 3; adb wait-for-device
  adb shell setprop persist.sys.locale fr-FR && adb shell setprop ctl.restart zygote
  sleep 5; adb wait-for-device; boot_wait; sleep 10
  adb shell input keyevent KEYCODE_WAKEUP
fi

adb install -r -g "$APK" || exit 1
# the debug build is older than the published release: lets the updater flow be exercised
adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow || true
adb logcat -c

key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.6; done; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/api${API}-$1.png"; echo "shot $1"; }

adb shell am start -n "$PKG/$ACT"
shot 01-accueil 10

# top bar: settings is the right-most button
key KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT
shot 02-focus-reglages 2
key KEYCODE_DPAD_CENTER
shot 03-reglages 4
# rows: [updates] [server name] ... -> edit dialog with keyboard, then cancel
key KEYCODE_DPAD_DOWN KEYCODE_DPAD_DOWN KEYCODE_DPAD_CENTER
shot 04-edition-nom 3
key KEYCODE_BACK KEYCODE_BACK
sleep 1
# the D-pad must be able to walk the whole list
for _ in $(seq 1 12); do key KEYCODE_DPAD_DOWN; done
shot 05-reglages-bas 2
key KEYCODE_BACK
shot 05b-retour-accueil 3

key KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_LEFT KEYCODE_DPAD_CENTER
shot 06-journaux 4
key KEYCODE_BACK

# standby: screen off/on must make the idle server announce itself again
adb shell input keyevent KEYCODE_SLEEP
sleep 6
adb shell input keyevent KEYCODE_WAKEUP
sleep 10
shot 06b-apres-veille 1
if adb logcat -d -s AirPlayService | grep -q "Screen on, announcing again"; then
  echo "Standby: re-announced after screen on"
else
  echo "::warning::API $API: no re-announce after screen on"
fi

# Wi-Fi drop: the server must follow the new network
if adb shell cmd connectivity airplane-mode enable >/dev/null 2>&1; then
  sleep 8
  adb shell cmd connectivity airplane-mode disable
  sleep 20
  adb logcat -d -s AirPlayService | grep -E "Network (lost|changed)|Starting server|retrying" | tail -8
  if adb logcat -d -s AirPlayService | grep -qE "Network changed, announcing again|Starting server \(network available\)"; then
    echo "Network drop: server followed the reconnect"
  else
    echo "::warning::API $API: no reaction to the network reconnect"
  fi
  shot 06c-apres-coupure-reseau 1
fi

# watchdog: kill the process like a TV in standby does; the server must come back by itself
PID=$(adb shell pidof "$PKG" | tr -d '\r')
if [ -n "$PID" ]; then
  key KEYCODE_HOME
  sleep 2
  adb shell run-as "$PKG" kill -9 "$PID" || true
  sleep 3
  echo "killed $PID, now: '$(adb shell pidof "$PKG" | tr -d '\r')'"
  for _ in $(seq 1 24); do
    NEW=$(adb shell pidof "$PKG" | tr -d '\r')
    [ -n "$NEW" ] && [ "$NEW" != "$PID" ] && adb logcat -d -s AirPlayService | grep -q "Server started" && break
    sleep 10
  done
  NEW=$(adb shell pidof "$PKG" | tr -d '\r')
  adb logcat -d -s AirPlayService | grep -E "Service created|Start requested|restarted by the system|Starting server" | tail -5
  adb shell run-as "$PKG" cat files/background.log 2>/dev/null | tail -5
  if [ -n "$NEW" ] && [ "$NEW" != "$PID" ]; then
    echo "Watchdog: server process came back ($PID -> $NEW)"
  else
    echo "::warning::API $API: server did not come back after the process was killed"
  fi
fi

# now playing (debug-only demo session with a fake track)
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/$ACT" --ez demo true
shot 07-lecture 6
# demo mode changes the sender volume ~8 s after start: the overlay must show
shot 07b-volume 4
key KEYCODE_DPAD_RIGHT
shot 08-lecture-focus-suivant 2

# app switch while "playing": must not crash
key KEYCODE_HOME
sleep 3
adb shell am start -n "$PKG/$ACT"
shot 09-retour-lecture 5

check_crash() {
  adb logcat -d > "$OUT/api${API}-logcat.txt"
  adb logcat -d -b crash > "$OUT/api${API}-crash.txt" || true
  [ -s "$OUT/api${API}-crash.txt" ] || rm -f "$OUT/api${API}-crash.txt"
  if grep -qs "FATAL EXCEPTION" "$OUT/api${API}-logcat.txt" "$OUT/api${API}-crash.txt"; then
    echo "::error::Crash detected on API $API"
    grep -A30 "FATAL EXCEPTION" "$OUT/api${API}-logcat.txt" | head -60
    exit 1
  fi
  echo "No crash on API $API"
}
check_crash

# in-app update: pill -> dialog -> download -> installer. Android 12+ lets an app update itself
# silently; the published release only ships ARM libs, so on this x86 emulator the updated
# app cannot run: from here on only the install result is checked, not crashes.
key KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_LEFT KEYCODE_DPAD_LEFT
shot 10-focus-mise-a-jour 2
key KEYCODE_DPAD_CENTER
shot 11-dialogue-mise-a-jour 3
key KEYCODE_DPAD_CENTER
shot 12-telechargement 4
shot 13-installateur 30
key KEYCODE_BACK
sleep 2
key KEYCODE_BACK

adb shell dumpsys package "$PKG" | grep -m1 -E "versionCode=" | tee "$OUT/api${API}-version-apres-maj.txt"
if grep -q "versionCode=1[0-9]\{5\}" "$OUT/api${API}-version-apres-maj.txt"; then
  echo "Update installed on API $API"
else
  echo "Update not installed on API $API (installer prompt left unconfirmed or ABI mismatch)"
fi

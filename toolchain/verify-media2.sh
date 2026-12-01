#!/usr/bin/env bash
# Focused media verification: 360 photo, SBS photo, flat photo, video modes and
# the import picker. Waits for the app to report each screen before capturing.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'
A="$TC/sdk/platform-tools/adb.exe"
PKG="com.gearvrreborn.home"

state() { "$A" logcat -d -s GVR:* | tail -1; }
wait_screen() {
  for i in $(seq 1 30); do
    case "$(state)" in *"screen=$1 "*) return 0 ;; esac
    sleep 1
  done
  echo "WARN: did not reach $1 (last: $(state))"
  return 1
}
key() { "$A" shell input keyevent "$1" >/dev/null 2>&1; }
shot() {
  "$A" shell screencap -p "/data/local/tmp/$1" >/dev/null 2>&1
  "$A" pull "/data/local/tmp/$1" "$(cygpath -w "$ROOT/dist/$1")" >/dev/null 2>&1
  echo "shot $1 :: $(state)"
}

"$A" shell am force-stop "$PKG"
"$A" logcat -c
"$A" shell am start -n "$PKG/.MainActivity" --ez no_tracking true >/dev/null 2>&1
sleep 9

# --- gallery and the import picker -------------------------------------------
key KEYCODE_ENTER
wait_screen Gallery
sleep 3
shot f1-gallery.png

key KEYCODE_MENU
sleep 5
shot f2-import-picker.png
key KEYCODE_BACK
sleep 3

# --- flat photo (index 2) ----------------------------------------------------
key KEYCODE_DPAD_RIGHT; sleep 2
key KEYCODE_DPAD_RIGHT; sleep 2
key KEYCODE_ENTER
sleep 6
shot f3-flat-photo.png
key KEYCODE_BACK
wait_screen Gallery

# --- side-by-side photo (index 0) -------------------------------------------
key KEYCODE_DPAD_LEFT; sleep 2
key KEYCODE_DPAD_LEFT; sleep 2
key KEYCODE_ENTER
sleep 6
shot f4-sbs-photo.png
key KEYCODE_BACK
wait_screen Gallery

# --- 360 photo (index 3) -----------------------------------------------------
key KEYCODE_DPAD_RIGHT; sleep 2
key KEYCODE_DPAD_RIGHT; sleep 2
key KEYCODE_DPAD_RIGHT; sleep 2
key KEYCODE_ENTER
sleep 6
shot f5-pano-photo.png
key KEYCODE_BACK
wait_screen Gallery

# --- video -------------------------------------------------------------------
key KEYCODE_BACK
sleep 3
for i in 1 2 3; do key KEYCODE_DPAD_RIGHT; sleep 2; done
key KEYCODE_ENTER
wait_screen Videos
sleep 4
shot f6-video-library.png
key KEYCODE_ENTER
sleep 9
shot f7-video-flat.png
key KEYCODE_DPAD_UP
sleep 4
shot f8-video-360.png
key KEYCODE_DPAD_UP
sleep 4
shot f9-video-sbs.png

echo "--- state tail ---"
"$A" logcat -d -s GVR:* | tail -4
"$A" logcat -d AndroidRuntime:E | tail -5
"$A" shell pidof "$PKG" && echo ALIVE
echo MEDIA2_DONE

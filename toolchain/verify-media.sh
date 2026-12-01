#!/usr/bin/env bash
# Media check: opens each imported test image, cycles flat/360/SBS/OU, then
# plays a real video, capturing a screenshot of every state.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'
A="$TC/sdk/platform-tools/adb.exe"
PKG="com.gearvrreborn.home"

state() { "$A" logcat -d -s GVR:* | tail -1; }
wait_screen() {
  for i in $(seq 1 25); do
    case "$(state)" in *"screen=$1 "*) return 0 ;; esac
    sleep 1
  done
  return 1
}
shot() {
  "$A" shell screencap -p "/data/local/tmp/$1" >/dev/null 2>&1
  "$A" pull "/data/local/tmp/$1" "$(cygpath -w "$ROOT/dist/$1")" >/dev/null 2>&1
  echo "shot $1"
}

"$A" shell am force-stop "$PKG"
"$A" logcat -c
"$A" shell am start -n "$PKG/.MainActivity" --ez no_tracking true >/dev/null 2>&1
sleep 9

"$A" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
wait_screen Gallery || echo "WARN: gallery not reached"
sleep 4
shot v1-gallery.png

# Each image: open, cycle every layout, screenshot, go back.
for idx in 0 1 2 3; do
  "$A" shell input keyevent KEYCODE_DPAD_RIGHT >/dev/null 2>&1
  sleep 2
done
# Selection now sits at index 3; walk back to the first tile.
for i in 1 2 3; do "$A" shell input keyevent KEYCODE_DPAD_LEFT >/dev/null 2>&1; sleep 1; done

for name in sbs ou flat pano; do
  "$A" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
  sleep 7
  shot "v-image-$name-default.png"
  # Cycle through the four layouts (flat -> 360 -> sbs -> ou).
  for m in 1 2 3; do
    "$A" shell input keyevent KEYCODE_DPAD_UP >/dev/null 2>&1
    sleep 3
    shot "v-image-$name-mode$m.png"
  done
  "$A" shell input keyevent KEYCODE_BACK >/dev/null 2>&1
  wait_screen Gallery || echo "WARN: back to gallery failed"
  sleep 2
  "$A" shell input keyevent KEYCODE_DPAD_RIGHT >/dev/null 2>&1
  sleep 2
done

# Back to Home, open the video player (Video Player is the 4th card).
"$A" shell input keyevent KEYCODE_BACK >/dev/null 2>&1
sleep 3
for i in 1 2 3; do "$A" shell input keyevent KEYCODE_DPAD_RIGHT >/dev/null 2>&1; sleep 2; done
"$A" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
sleep 5
shot v2-video-library.png

"$A" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
sleep 10
shot v3-video-flat.png
"$A" logcat -d -s GVR:* MediaPlayer:* | tail -3

"$A" shell input keyevent KEYCODE_DPAD_UP >/dev/null 2>&1
sleep 5
shot v4-video-360.png
"$A" shell input keyevent KEYCODE_DPAD_UP >/dev/null 2>&1
sleep 5
shot v5-video-sbs.png

echo "--- errors ---"
"$A" logcat -d AndroidRuntime:E GVR:* | tail -8
"$A" shell pidof "$PKG" && echo ALIVE
echo MEDIA_CHECK_DONE

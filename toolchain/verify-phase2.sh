#!/usr/bin/env bash
# Phase 2 check: install, launch on the lodge home, open the browser, type a
# URL through the system keyboard, load it and click on the page.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
export ANDROID_SDK_ROOT="$TC/sdk"
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'
ADB="$TC/sdk/platform-tools/adb.exe"
PKG="com.gearvrreborn.home"

"$ADB" start-server >/dev/null 2>&1
for i in $(seq 1 90); do
  [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')" = "1" ] && break
  sleep 3
done
[ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r\n')" = "1" ] || { echo BOOT_FAIL; exit 1; }

"$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1
"$ADB" shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1

echo "== install =="
"$ADB" install -r "$(cygpath -w "$ROOT/dist/GearVRReborn-debug.apk")" 2>&1 | tail -1

echo "== fresh prefs, launch on lodge home =="
"$ADB" shell pm clear "$PKG" >/dev/null 2>&1
"$ADB" logcat -c 2>/dev/null
"$ADB" shell am start -n "$PKG/.MainActivity" --ez no_tracking true 2>&1 | tail -1
sleep 12

shot() {
  "$ADB" shell screencap -p "/data/local/tmp/$1" >/dev/null 2>&1
  "$ADB" pull "/data/local/tmp/$1" "$(cygpath -w "$ROOT/dist/$1")" 2>&1 | tail -1
}

shot p2-01-home.png

echo "== open browser (4 carousel steps right) =="
for i in 1 2 3 4; do
  "$ADB" shell input keyevent KEYCODE_DPAD_RIGHT >/dev/null 2>&1
  sleep 1
done
"$ADB" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
sleep 18
shot p2-02-browser.png
"$ADB" logcat -d -s GVR:* | tail -2

echo "== type a URL (MENU opens the keyboard) =="
"$ADB" shell input keyevent KEYCODE_MENU >/dev/null 2>&1
sleep 4
"$ADB" shell input text "example.com" >/dev/null 2>&1
sleep 2
shot p2-03-typing.png
"$ADB" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
sleep 14
shot p2-04-loaded.png

echo "== click the page (gaze centre) =="
"$ADB" shell input keyevent KEYCODE_ENTER >/dev/null 2>&1
sleep 10
shot p2-05-click.png

echo "== log =="
"$ADB" logcat -d -s GVR:* AndroidRuntime:E chromium:* | tail -25
echo "--- alive ---"
"$ADB" shell pidof "$PKG" && echo APP_PROCESS_ALIVE
echo "PHASE2_DONE"

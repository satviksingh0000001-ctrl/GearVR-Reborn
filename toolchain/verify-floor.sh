#!/usr/bin/env bash
# Focused check: boot the emulator, install the current APK, launch with sensor
# tracking disabled (so the virtual pose cannot tilt the view), then capture
# screenshots and the GVR diagnostic log.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
JDK_DIR="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d | head -1)"
export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_SDK_ROOT="$TC/sdk"
export ANDROID_HOME="$TC/sdk"
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'

ADB="$TC/sdk/platform-tools/adb.exe"
EMU="$TC/sdk/emulator/emulator.exe"
AVD="gvr35"
PKG="com.gearvrreborn.home"

"$ADB" start-server >/dev/null 2>&1

if ! "$ADB" devices | grep -q "emulator-"; then
  echo "== start emulator =="
  "$EMU" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
    -gpu swiftshader_indirect -accel auto > "$TC/emulator3.log" 2>&1 &
  for i in $(seq 1 100); do
    B="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')"
    [ "$B" = "1" ] && break
    sleep 4
  done
fi

if [ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r\n')" != "1" ]; then
  echo "BOOT_FAIL"; tail -30 "$TC/emulator3.log"; exit 1
fi
"$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1
sleep 1

echo "== install =="
"$ADB" install -r "$(cygpath -w "$ROOT/dist/GearVRReborn-debug.apk")" 2>&1 | tail -2

echo "== launch (no tracking) =="
"$ADB" shell am force-stop "$PKG"
"$ADB" logcat -c
"$ADB" shell am start -n "$PKG/.MainActivity" --ez no_tracking true 2>&1 | tail -2
sleep 5

shot() {
  "$ADB" shell screencap -p "/data/local/tmp/$1" >/dev/null 2>&1
  "$ADB" pull "/data/local/tmp/$1" "$(cygpath -w "$ROOT/dist/$1")" 2>&1 | tail -1
}

shot f-01-stereo.png
sleep 2
shot f-02-stereo.png

echo "== mono via MENU =="
"$ADB" shell input keyevent KEYCODE_MENU >/dev/null 2>&1
sleep 3
shot f-03-mono.png

echo "== back to stereo =="
"$ADB" shell input keyevent KEYCODE_MENU >/dev/null 2>&1
sleep 3
shot f-04-stereo-again.png

echo "== gvr log =="
"$ADB" logcat -d -s GVR:* AndroidRuntime:E > "$(cygpath -w "$ROOT/dist/floor-logcat.txt")" 2>&1
grep -a "GVR" "$ROOT/dist/floor-logcat.txt" | tail -12
echo "--- alive ---"
"$ADB" shell pidof "$PKG" && echo APP_PROCESS_ALIVE
echo "FLOOR_CHECK_DONE"

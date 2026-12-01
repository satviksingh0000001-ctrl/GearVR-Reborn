#!/usr/bin/env bash
# Compatibility run on a chosen AVD: boot it, install the current APK, launch it
# with sensor tracking disabled and capture a screenshot plus the GVR log.
# Usage: verify-android-version.sh <avd-name> <output-tag>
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
AVD="${1:?usage: verify-android-version.sh <avd> <tag>}"
TAG="${2:?usage: verify-android-version.sh <avd> <tag>}"
PKG="com.gearvrreborn.home"

"$ADB" start-server >/dev/null 2>&1
# Only ever talk to the one emulator this script started.
"$ADB" emu kill >/dev/null 2>&1
sleep 4

"$EMU" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -accel auto > "$TC/emulator-$TAG.log" 2>&1 &
for i in $(seq 1 120); do
  [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')" = "1" ] && break
  sleep 4
done

echo "== release =="
"$ADB" shell getprop ro.build.version.release
"$ADB" shell getprop ro.build.version.sdk

if [ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r\n')" != "1" ]; then
  echo "BOOT_FAIL"; tail -30 "$TC/emulator-$TAG.log"; exit 1
fi
"$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1

echo "== install =="
"$ADB" install -r "$(cygpath -w "$ROOT/dist/GearVRReborn-debug.apk")" 2>&1 | tail -2

echo "== launch =="
"$ADB" shell am force-stop "$PKG"
"$ADB" shell am start -n "$PKG/.MainActivity" --ez no_tracking true 2>&1 | tail -1
sleep 12
"$ADB" shell screencap -p "/data/local/tmp/$TAG.png" >/dev/null 2>&1
"$ADB" pull "/data/local/tmp/$TAG.png" "$(cygpath -w "$ROOT/dist/$TAG-home.png")" 2>&1 | tail -1

echo "== log =="
"$ADB" logcat -d -s GVR:* AndroidRuntime:E > "$(cygpath -w "$ROOT/dist/$TAG-logcat.txt")" 2>&1
grep -a "GVR\|FATAL" "$ROOT/dist/$TAG-logcat.txt" | tail -8
echo "--- alive ---"
"$ADB" shell pidof "$PKG" && echo APP_PROCESS_ALIVE
echo "CHECK_DONE_$TAG"

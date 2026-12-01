#!/usr/bin/env bash
# Boots the already-provisioned emulator, launches the app and captures real
# screenshots + a full logcat into dist/.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
JDK_DIR="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d | head -1)"
export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_SDK_ROOT="$TC/sdk"
export ANDROID_HOME="$TC/sdk"
# Git Bash rewrites /data/... into Windows paths; keep device paths intact.
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'

ADB="$TC/sdk/platform-tools/adb.exe"
EMU="$TC/sdk/emulator/emulator.exe"
AVD="gvr35"
PKG="com.gearvrreborn.home"

"$ADB" start-server >/dev/null 2>&1

echo "== start emulator =="
"$EMU" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -accel auto > "$TC/emulator2.log" 2>&1 &
EMUPID=$!

echo "== wait for boot =="
for i in $(seq 1 90); do
  B="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')"
  [ "$B" = "1" ] && break
  sleep 4
done
if [ "$("$ADB" shell getprop sys.boot_completed | tr -d '\r\n')" != "1" ]; then
  echo "BOOT_FAIL"; tail -30 "$TC/emulator2.log"; exit 1
fi
"$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1
"$ADB" shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1
"$ADB" shell settings put global window_animation_scale 0 >/dev/null 2>&1
"$ADB" shell settings put global transition_animation_scale 0 >/dev/null 2>&1
"$ADB" shell settings put global animator_duration_scale 0 >/dev/null 2>&1
sleep 2

echo "== install =="
"$ADB" install -r "$ROOT/dist/GearVRReborn-debug.apk" 2>&1 | tail -2

echo "== launch =="
"$ADB" logcat -c
"$ADB" shell am start -W -n "$PKG/.MainActivity" 2>&1 | tail -4
sleep 2

shot() {
  local name="$1"
  "$ADB" shell screencap -p "/data/local/tmp/$name" >/dev/null 2>&1
  "$ADB" pull "/data/local/tmp/$name" "$ROOT/dist/$name" 2>&1 | tail -1
}

shot shot-01-home.png
sleep 3
shot shot-02-after-dwell.png
"$ADB" shell input keyevent 4 >/dev/null 2>&1
sleep 1
shot shot-03-back.png
# swipe right moves the carousel to Settings, tap opens it
"$ADB" shell input swipe 400 540 1000 540 80 >/dev/null 2>&1
sleep 2
shot shot-04-carousel.png
"$ADB" shell input tap 1170 540 >/dev/null 2>&1
sleep 2
shot shot-05-settings.png
"$ADB" shell input keyevent 4 >/dev/null 2>&1
sleep 1
shot shot-06-home-again.png

echo "== logs =="
"$ADB" logcat -d > "$ROOT/dist/logcat-full.txt" 2>&1
grep -aE "GVR|AndroidRuntime|FATAL|glError|gearvrreborn" "$ROOT/dist/logcat-full.txt" | tail -30
echo "--- app alive? ---"
"$ADB" shell pidof "$PKG" && echo "APP_PROCESS_ALIVE"
"$ADB" shell dumpsys window | grep -a mCurrentFocus | head -2

"$ADB" emu kill >/dev/null 2>&1
echo "SHOTS_DONE"

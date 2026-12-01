#!/usr/bin/env bash
# Boots an Android 15 emulator, installs the built APK, drives it a little and
# captures screenshots + logs into dist/. Everything stays inside .toolchain/.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
JDK_DIR="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d | head -1)"
export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_SDK_ROOT="$TC/sdk"
export ANDROID_HOME="$TC/sdk"

SDKMAN="$TC/sdk/cmdline-tools/latest/bin/sdkmanager.bat"
AVDMAN="$TC/sdk/cmdline-tools/latest/bin/avdmanager.bat"
ADB="$TC/sdk/platform-tools/adb.exe"
EMU="$TC/sdk/emulator/emulator.exe"
AVD="gvr35"
IMG="system-images;android-35;google_apis;x86_64"

echo "== install emulator packages =="
yes 2>/dev/null | "$SDKMAN" --sdk_root="$TC/sdk" --licenses >/dev/null 2>&1 || true
"$SDKMAN" --sdk_root="$TC/sdk" --install "emulator" "$IMG" || { echo "PKG_FAIL"; exit 1; }

echo "== create AVD =="
echo no | "$AVDMAN" create avd -n "$AVD" -k "$IMG" -d pixel_5 --force || { echo "AVD_FAIL"; exit 1; }

echo "== start emulator =="
"$EMU" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -accel auto -netdelay none -netspeed full \
  > "$TC/emulator.log" 2>&1 &
EMUPID=$!

echo "== wait for device =="
for i in $(seq 1 60); do
  if "$ADB" devices | grep -q "emulator-$AVD\|emulator-[0-9]*[[:space:]]*device"; then break; fi
  sleep 5
done
"$ADB" wait-for-device

echo "== wait for boot =="
BOOTED=0
for i in $(seq 1 90); do
  BOOT="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')"
  if [ "$BOOT" = "1" ]; then BOOTED=1; break; fi
  sleep 5
done
if [ "$BOOTED" != "1" ]; then
  echo "BOOT_FAIL"
  tail -40 "$TC/emulator.log"
  exit 1
fi

echo "== disable animations =="
"$ADB" shell settings put global window_animation_scale 0
"$ADB" shell settings put global transition_animation_scale 0
"$ADB" shell settings put global animator_duration_scale 0

echo "== install =="
"$ADB" install -r "$ROOT/dist/GearVRReborn-debug.apk" || { echo "INSTALL_FAIL"; exit 1; }

echo "== launch =="
"$ADB" logcat -c
"$ADB" shell am start -n com.gearvrreborn.home/.MainActivity
sleep 2

cap() {
  "$ADB" shell screencap -p /sdcard/"$1" >/dev/null 2>&1
  "$ADB" pull /sdcard/"$1" "$ROOT/dist/$1" >/dev/null 2>&1
  echo "captured $1"
}

cap screen-01-home.png
sleep 3
cap screen-02-dwell.png
"$ADB" shell input keyevent 4
sleep 1
cap screen-03-back.png
"$ADB" shell input keyevent 4
sleep 1
cap screen-04-home2.png

echo "== graphics / crash log =="
"$ADB" logcat -d -s GVR:* AndroidRuntime:E libEGL:E OpenGLRenderer:E > "$ROOT/dist/logcat.txt" 2>&1
tail -30 "$ROOT/dist/logcat.txt"

echo "== package state =="
"$ADB" shell dumpsys activity activities | grep -i "gearvrreborn" | head -5
"$ADB" shell pidof com.gearvrreborn.home && echo "APP_PROCESS_ALIVE"

echo "== shutdown =="
"$ADB" emu kill >/dev/null 2>&1
echo "EMULATOR_TEST_DONE"

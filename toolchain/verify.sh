#!/usr/bin/env bash
# Clean-room verification: restart the emulator, install, disable dwell selection
# via the app's own SharedPreferences, then walk home -> gallery -> carousel ->
# settings capturing a screenshot at each step.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
export JAVA_HOME="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d | head -1)"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_SDK_ROOT="$TC/sdk"
export ANDROID_HOME="$TC/sdk"
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL='*'

ADB="$TC/sdk/platform-tools/adb.exe"
EMU="$TC/sdk/emulator/emulator.exe"
AVD="gvr35"
PKG="com.gearvrreborn.home"

echo "== stop any running emulator =="
"$ADB" emu kill >/dev/null 2>&1
for i in $(seq 1 20); do
  tasklist 2>/dev/null | grep -qi "emulator.exe" || break
  sleep 2
done
sleep 3

echo "== start emulator =="
"$EMU" -avd "$AVD" -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -accel auto -memory 3072 > "$TC/verify-emu.log" 2>&1 &
sleep 8

"$ADB" wait-for-device
echo "== wait for full boot =="
OK=0
for i in $(seq 1 90); do
  B="$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')"
  if [ "$B" = "1" ] && "$ADB" shell service check activity 2>/dev/null | grep -q "found"; then
    OK=1; break
  fi
  sleep 4
done
if [ "$OK" != "1" ]; then echo "BOOT_FAIL"; tail -20 "$TC/verify-emu.log"; exit 1; fi
echo "booted"
sleep 20

"$ADB" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
"$ADB" shell wm dismiss-keyguard >/dev/null 2>&1
"$ADB" shell settings put secure immersive_mode_confirmations confirmed >/dev/null 2>&1
for s in window_animation_scale transition_animation_scale animator_duration_scale; do
  "$ADB" shell settings put global "$s" 0 >/dev/null 2>&1
done

echo "== install =="
"$ADB" install -r "$ROOT/dist/GearVRReborn-debug.apk" 2>&1 | tail -2

echo "== disable dwell (so screenshots are stable) =="
"$ADB" shell am force-stop "$PKG" >/dev/null 2>&1
sleep 1
printf '%s' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><float name="dwell" value="0.0" /></map>' \
  | "$ADB" shell "run-as $PKG sh -c 'cat > shared_prefs/gearvr_reborn.xml'" 2>&1 | tail -2

echo "== launch =="
"$ADB" logcat -c
"$ADB" shell am start -W -n "$PKG/.MainActivity" 2>&1 | tail -3
sleep 4

shot() {
  "$ADB" shell screencap -p "/data/local/tmp/$1" >/dev/null 2>&1
  "$ADB" pull "/data/local/tmp/$1" "$ROOT/dist/$1" 2>&1 | tail -1
}

shot v-01-home.png

echo "== tap centre (Gallery) =="
"$ADB" shell input tap 1170 540 >/dev/null 2>&1
sleep 3
shot v-02-gallery.png

"$ADB" shell input keyevent 4 >/dev/null 2>&1
sleep 2
shot v-03-back-home.png

echo "== swipe right (Settings card) =="
"$ADB" shell input swipe 400 540 1000 540 60 >/dev/null 2>&1
sleep 2
shot v-04-carousel.png

echo "== tap centre (Settings) =="
"$ADB" shell input tap 1170 540 >/dev/null 2>&1
sleep 3
shot v-05-settings.png

echo "== theme change via settings row (Environment) =="
"$ADB" shell input tap 700 430 >/dev/null 2>&1
sleep 2
shot v-06-theme-changed.png

echo "== logs =="
"$ADB" logcat -d 2>/dev/null | grep -aE "GVR|FATAL|glError|AndroidRuntime|gearvrreborn" | tail -20
echo "== alive =="
"$ADB" shell pidof "$PKG" && echo APP_ALIVE
"$ADB" shell dumpsys window 2>/dev/null | grep -a mCurrentFocus | head -1
ls -lh "$ROOT/dist"/v-*.png 2>/dev/null
echo VERIFY_DONE

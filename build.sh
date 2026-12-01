#!/usr/bin/env bash
# Builds GearVR Reborn with the plain Android SDK tools (aapt2 + kotlinc + d8
# + apksigner) instead of Gradle, so the APK can be produced offline.
# Requires ./toolchain/bootstrap.sh to have populated .toolchain/
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
TC="$ROOT/.toolchain"
BUILD="$ROOT/build"
OUT="$ROOT/dist"

JDK_DIR="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d 2>/dev/null | head -1)"
if [ -z "${JDK_DIR:-}" ]; then
  echo "ERROR: no JDK in .toolchain — run toolchain/bootstrap.sh first" >&2
  exit 1
fi
export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"

SDK="$TC/sdk"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"

for tool in "$BT/aapt2.exe" "$BT/d8.bat" "$BT/zipalign.exe" "$BT/apksigner.bat"; do
  if [ ! -e "$tool" ]; then
    echo "ERROR: missing $tool — run toolchain/bootstrap.sh" >&2
    exit 1
  fi
done
if [ ! -f "$ANDROID_JAR" ]; then
  echo "ERROR: missing android.jar — run toolchain/bootstrap.sh" >&2
  exit 1
fi

if [ -f "$TC/kotlinc/bin/kotlinc.bat" ]; then
  KOTLINC="$TC/kotlinc/bin/kotlinc.bat"
else
  KOTLINC="$TC/kotlinc/bin/kotlinc"
fi

echo "== clean =="
rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$OUT"

echo "== aapt2 compile (resources) =="
"$BT/aapt2.exe" compile --dir "$ROOT/app/src/main/res" -o "$BUILD/res.zip"

echo "== aapt2 link (manifest) =="
"$BT/aapt2.exe" link \
  -o "$BUILD/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 35 \
  --auto-add-overlay

echo "== kotlinc =="
# shellcheck disable=SC2046
"$KOTLINC" \
  -classpath "$ANDROID_JAR" \
  -jvm-target 17 \
  -nowarn \
  -d "$BUILD/classes" \
  $(find "$ROOT/app/src/main/java" -name '*.kt') \
  $(find "$BUILD/gen" -name 'R.java')

echo "== javac (R.java) =="
javac -source 17 -target 17 -nowarn -classpath "$ANDROID_JAR" \
  -d "$BUILD/classes" "$(find "$BUILD/gen" -name 'R.java')"

echo "== d8 (dex) =="
STDLIB="$TC/kotlinc/lib/kotlin-stdlib.jar"
# Bundle the class files into one jar first: d8 takes a jar, and it keeps the
# Windows command line far below the length limit.
(cd "$BUILD/classes" && jar cf "$BUILD/classes.jar" .)
"$BT/d8.bat" --min-api 26 --lib "$ANDROID_JAR" \
  --output "$BUILD/dex" \
  "$BUILD/classes.jar" "$STDLIB"

echo "== package =="
cp "$BUILD/base.apk" "$BUILD/unaligned.apk"
if command -v zip >/dev/null 2>&1; then
  (cd "$BUILD/dex" && zip -q "$BUILD/unaligned.apk" classes.dex)
else
  (cd "$BUILD/dex" && jar uf "$BUILD/unaligned.apk" classes.dex)
fi

echo "== zipalign =="
"$BT/zipalign.exe" -f -p 4 "$BUILD/unaligned.apk" "$BUILD/aligned.apk"

echo "== sign =="
KEYSTORE="$ROOT/keystore/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$ROOT/keystore"
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi

"$BT/apksigner.bat" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "$OUT/GearVRReborn-debug.apk" \
  "$BUILD/aligned.apk"

echo "== verify =="
"$BT/apksigner.bat" verify --print-certs "$OUT/GearVRReborn-debug.apk" | head -5
"$BT/aapt2.exe" dump badging "$OUT/GearVRReborn-debug.apk" | head -6
ls -lh "$OUT/GearVRReborn-debug.apk"
echo "== BUILD OK =="

#!/usr/bin/env bash
# Provisions a local, self-contained Android build toolchain inside .toolchain/
# (JDK 17 + Android cmdline-tools/SDK + Kotlin compiler). Nothing is installed
# system-wide; delete .toolchain/ to remove everything.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TC="$ROOT/.toolchain"
mkdir -p "$TC"
cd "$TC"

echo "== 1/4 JDK 17 =="
if [ ! -d "$TC/jdk" ]; then
  curl -fL --retry 3 --retry-delay 2 -o jdk.zip \
    "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
  mkdir -p "$TC/jdk"
  unzip -q jdk.zip -d "$TC/jdk"
  rm -f jdk.zip
fi
JDK_DIR="$(find "$TC/jdk" -maxdepth 1 -mindepth 1 -type d | head -1)"
export JAVA_HOME="$JDK_DIR"
export PATH="$JAVA_HOME/bin:$PATH"
java -version

echo "== 2/4 Android cmdline-tools =="
if [ ! -d "$TC/sdk/cmdline-tools/latest" ]; then
  curl -fL --retry 3 --retry-delay 2 -o cmdline.zip \
    "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
  mkdir -p "$TC/sdk/cmdline-tools"
  unzip -q cmdline.zip -d "$TC/sdk/cmdline-tools"
  rm -f cmdline.zip
  mv "$TC/sdk/cmdline-tools/cmdline-tools" "$TC/sdk/cmdline-tools/latest"
fi
export ANDROID_HOME="$TC/sdk"
export ANDROID_SDK_ROOT="$TC/sdk"

echo "== 3/4 SDK packages =="
SDKMAN="$TC/sdk/cmdline-tools/latest/bin/sdkmanager.bat"
# accept licenses (ignore failure of the yes pipe itself)
yes 2>/dev/null | "$SDKMAN" --sdk_root="$TC/sdk" --licenses >/dev/null 2>&1 || true
"$SDKMAN" --sdk_root="$TC/sdk" --install \
  "platform-tools" "platforms;android-35" "build-tools;35.0.0"

echo "== 4/4 Kotlin compiler =="
if [ ! -d "$TC/kotlinc" ]; then
  curl -fL --retry 3 --retry-delay 2 -o kotlin.zip \
    "https://github.com/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip"
  unzip -q kotlin.zip -d "$TC"
  rm -f kotlin.zip
fi

echo "== TOOLCHAIN READY =="

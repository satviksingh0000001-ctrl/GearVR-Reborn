# GearVR Reborn — Phase 1

A native Android stereoscopic VR application that recreates the *feel* of the original
Samsung Gear VR / Oculus Home: a 3D room with a curved carousel of floating app cards,
gaze-driven navigation, themed environments, a working media gallery and functional
settings — running entirely without Oculus Home, Samsung VR Service, VrApi or any
Oculus account.

Everything is original: no Oculus code, assets, fonts or trademarks are used or
redistributed. All geometry is procedural, all UI is drawn at runtime with the platform
Canvas, and the renderer is written directly against OpenGL ES 2.0.

## Download the app

The ready-to-install APK is committed to this repository — it is **not** in the repo root,
it lives in the `dist/` folder:

**[`dist/GearVRReborn-debug.apk`](dist/GearVRReborn-debug.apk)** (807,320 bytes, debug-signed, `minSdk 26` / `targetSdk 35`)

Direct download link (no clone needed):

```
https://github.com/satviksingh0000001-ctrl/GearVR-Reborn/raw/main/dist/GearVRReborn-debug.apk
```

Open that link in a phone browser and the APK downloads straight away; the GitHub page for
[`dist/GearVRReborn-debug.apk`](dist/GearVRReborn-debug.apk) has a *Download raw file*
button if you prefer to browse first. You can also clone the repo and
run `adb install -r dist/GearVRReborn-debug.apk`. On the phone itself, enable
*Install unknown apps* for your browser/file manager, then open the downloaded `.apk`.

```
app/src/main/java/com/gearvrreborn/home/
├── MainActivity.kt              Activity, immersive mode, permissions, display rotation
├── VRSurfaceView.kt             GLSurfaceView, touch/key plumbing
├── engine/
│   ├── Mat4.kt                  column-major matrix maths
│   ├── GLUtil.kt                shader/texture helpers, fixed attribute locations
│   ├── Shaders.kt               all GLSL ES 1.00 sources
│   ├── Mesh.kt                  VBO/IBO mesh + procedural cube/sphere/plane/quad
│   ├── HeadTracker.kt           rotation-vector head tracking, display-aware, recentre
│   ├── VRInput.kt               tap/swipe/key → VRAction, with gaze fallback
│   ├── Panel.kt                 textured quad in 3D + ray/quad hit test + texture janitor
│   └── UIPainter.kt             Canvas-drawn cards, rows, text blocks, reticle, glyphs
├── render/
│   ├── SceneRenderer.kt         programs, environment, panels, 360 sphere, composite
│   └── VRRenderer.kt            per-eye FBOs, lens distortion composite, screen stack, dwell
├── data/
│   ├── Theme.kt                 5 home environments
│   ├── Prefs.kt                 persistent settings
│   ├── DeviceCompat.kt          capability detection + compatibility report
│   └── GalleryLoader.kt         MediaStore images/videos + thumbnail decoding
└── ui/
    ├── Screen.kt                panel container + hover animation + hit testing
    ├── HomeScreen.kt            the carousel home environment
    ├── GalleryScreen.kt         paged media wall
    ├── ImageViewerScreen.kt     image viewer + equirectangular 360 mode
    ├── SettingsScreen.kt        live settings rows
    ├── InfoScreen.kt            paginated text
    ├── GamesScreen.kt           games hub
    └── GameScreen.kt            "Orbit Targets" playable demo
```

## Build

### Option A — the included script (no Gradle, no Android Studio)

```bash
./toolchain/bootstrap.sh   # one-off: JDK 17, Android SDK 35, build-tools 35, Kotlin 2.0.21
./build.sh                 # → dist/GearVRReborn-debug.apk
```

`bootstrap.sh` downloads everything into `.toolchain/` (git-ignored, ~1.5 GB). Nothing is
installed system-wide. `build.sh` runs `aapt2 → kotlinc → javac → d8 → zipalign →
apksigner` and prints the signing certificate plus `aapt2 dump badging` output at the end.
The debug keystore is generated into `keystore/` (also git-ignored).

### Option B — Android Studio

Open the repository root; `settings.gradle.kts` + `app/build.gradle.kts` are ready. Gradle
will fetch AGP 8.7.3 and Kotlin 2.0.21, then `Run ▸ app`. There are **no** library
dependencies at all (no AndroidX, no Cardboard, no GearVRf), so the build is trivial.

### Install on a phone

```bash
adb install -r dist/GearVRReborn-debug.apk
adb shell am start -n com.gearvrreborn.home/.MainActivity
```

`minSdk 26` (Android 8.0) — required because the app targets the classic Gear VR phone
range as well as current devices — `targetSdk 35` (Android 15).

The build was verified running on Android 15, **16 (API 36)** and **17 (API 37)** emulators;
see `docs/DEVICE_COMPATIBILITY.md` for the measurements and the one caveat about publishing to
Google Play (which requires `targetSdk 36` for new uploads since 31 August 2026).

## Controls

| Input | Action |
|---|---|
| Look (gyroscope) | Move the gaze cursor |
| Dwell on a card | Select it — **off by default**; enable "Dwell select" in Settings (1.4 s / 2.0 s) as a fallback for hands-free use |
| Touchpad tap / tap anywhere / `ENTER` / gamepad A | Select |
| Swipe left / right, `DPAD_LEFT/RIGHT` | Move carousel, gallery page, info page |
| Swipe up / down, `DPAD_UP/DOWN` | Secondary action (zoom, 360 toggle, pages) |
| Back key / `ESC` / gamepad B | Back, and exit from Home |
| Long press, `R` | Recentre the view |
| `MENU` / gamepad Start | Toggle stereo ⇄ mono |

**Stereo is the default.** A single full-screen view can be selected in Settings for
phone-only testing, and `MENU` toggles between the two at runtime.

## Requirements / reality check

* A **Gear VR headset cannot be used with a Galaxy S25 or a Realme P4.** Samsung ended Gear
  VR compatibility after the Galaxy S10 / Note 9, so those phones have no dock support, no
  Samsung VR Service and no path for the headset's side touchpad to deliver events. The app
  is designed around that: gaze aiming plus tap/ENTER is the primary selection method, dwell
  selection is available as an optional hands-free fallback, and any input source is accepted. See `docs/DEVICE_COMPATIBILITY.md`.
* Any passive phone holder (Cardboard-style shell, plastic VR box) works: the app is a
  normal landscape stereoscopic renderer with adjustable IPD, FOV and lens distortion.
* No Oculus account and no Google account are needed. Only the browser uses the network
  (`INTERNET`); imported media stays in app storage and nothing is uploaded anywhere.

## Known limitations (Phase 1)

See `docs/FEATURES.md` for the full completed/incomplete list. The headline items:

* Headset side touchpad / back key / proximity sensor: **not reachable** on modern phones (hardware).
* DRM sites (Netflix, Disney+, Prime) stay black in the browser: Widevine is not
  available to the embedded WebView and secure surfaces cannot be captured. Ordinary
  video sites and YouTube work.
* Browser works (WebView). The Applications card is still a labelled placeholder.
* No app store, no accounts, no cloud sync, no saved game scores.

## Documentation

* `docs/RESEARCH.md` — SDK/framework research and the architecture decision
* `docs/DEVICE_COMPATIBILITY.md` — device detection, measured capabilities, limitations
* `docs/FEATURES.md` — what is done, what is partial, what is not started
* `docs/TESTING.md` — test strategy and exactly what was executed

# Testing — what was actually run

This document records the verification that was genuinely performed for Phase 1, the
measurements behind each claim, and everything that was **not** tested. Nothing below was
verified on a physical phone.

## Environment

| Item | Value |
|---|---|
| Host | Windows 11, Git Bash (MSYS), no Android Studio involved |
| JDK | Temurin 17.0.x (inside `.toolchain/jdk`) |
| Android SDK | platform 35, build-tools 35.0.0 (`aapt2`, `d8`, `zipalign`, `apksigner`) |
| Kotlin | 2.0.21 compiler (inside `.toolchain/kotlinc`) |
| Device under test | AVD `gvr35` — Android 15 (API 35), x86_64, headless (`-no-window`), 2340×1080 |
| GPU | SwiftShader software OpenGL ES (`-gpu swiftshader_indirect`) — **not** a real mobile GPU |
| Input used | `adb shell input keyevent` / `input tap` (synthetic headless input, no real touchpad) |

Because the emulator has a software GPU, frame rate and driver robustness results say
nothing about a Galaxy S25 or a Realme P4.

## Commands

```bash
./toolchain/bootstrap.sh          # one-off toolchain download (git-ignored .toolchain/)
./build.sh                        # → dist/GearVRReborn-debug.apk, prints == BUILD OK ==
bash toolchain/verify-floor.sh    # boots AVD, installs, launches, captures screenshots + log
python toolchain/analyze_shot.py dist/f-04-stereo-again.png   # per-band pixel statistics
```

`verify-floor.sh` launches with `am start … --ez no_tracking true`, which disables the
rotation-vector sensor so the virtual pose cannot tilt the view on an emulator that has no
usable gyroscope. This is a debug hook in `HeadTracker`, not a shipped UI feature.

## Checks that passed

| # | Check | Evidence |
|---|---|---|
| 1 | Offline build produces a signed APK | `== BUILD OK ==`; `apksigner verify --print-certs` → `CN=Android Debug`, SHA-256 `b04ec6f2…3ed3a5b8`; `aapt2 dump badging` → `com.gearvrreborn.home`, `1.0-phase1`, minSdk 26, targetSdk 35; 753 KB |
| 2 | Install and cold launch | `adb install -r` → `Success`; process alive after launch (`pidof`), no `AndroidRuntime` fatal in logcat |
| 3 | GL initialisation | every shader compiles and links; renderer state line reports `err=[]` |
| 4 | Per-eye framebuffers complete | `fbo[0]=2 status=0x8cd5 depthBits=16 size=1170x1080` and `fbo[1]=3 … 1170x1080` (`0x8CD5` = `GL_FRAMEBUFFER_COMPLETE`) |
| 5 | Stereo rendering | `screen=Home … eyes=1170x1080/stereo surf=2340x1080 fbo=2,3 vp=1170,0,1170,1080`; `dist/stereo-check.png` shows two barrel-distorted eyes, floor grid, pillars and cards |
| 6 | Mono rendering via `MENU` | `eyes=2340x1080/mono … fbo=1,0 vp=0,0,2340,1080`; single full-screen view |
| 7 | `MENU` maps to stereo/mono toggle | key event `KEYCODE_MENU` in `VRInput.onKeyDown` → `VRAction.MENU`; state line flips as above |
| 8 | Home environment geometry | sky gradient + star field, floor grid at y = −1.65, pillars, curved card row — all visible in `dist/f-04-stereo-again.png` and `dist/stereo-check.png` |
| 9 | Card text renders upright | V-flip fix in `TEX_FS` verified visually: "GEARVR REBORN", card labels "Gallery / Settings / VR Games" read correctly |
| 10 | Dwell selection is off by default | app remains on the Home screen indefinitely without navigation (no auto-select of the card under the reticle) |
| 11 | Screen navigation | Gallery opened, `BACK` returned to Home; history stack behaves |
| 12 | Runtime permission flow | `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` requested and granted via `pm grant`; Gallery opens without a crash on an empty MediaStore |
| 13 | Theme persistence | selected environment survives a process restart (value read back from `shared_prefs/gearvr_reborn.xml`) |
| 14 | No crash across a session | `err=[]` in every state line; `fps=10.4` steady |
| 15 | Final build renders the same stereo scene | last capture `dist/final-stereo.png`: two eyes, complete floor grid, pillars, cards, upright header text; `fbo[0]=1`, `fbo[1]=2`, `1170x1080`, `status=0x8cd5` |

### The floor bug (found and fixed during testing)

Symptom: from the second frame onward the floor grid, pillars and planet disappeared,
leaving only stars — i.e. the environment was missing its ground.

Diagnosis: pixel statistics of the mono screenshots showed the bottom rows were star-field
only (mean RGB ≈ 4.0, 4.4, 8.4) while the Classic Home floor colour is (0.030, 0.032, 0.055)
plus grid lines. `SceneRenderer.composite()` ended with `glDepthMask(false)`, and
`glClear(GL_DEPTH_BUFFER_BIT)` is masked by the depth write mask, so the depth buffer was
never cleared after the first frame. Stale near-plane depth from the previous frame then
rejected the floor and pillars in every following frame.

Fix: `composite()` now restores `glDepthMask(true)` and depth testing; `beginFrame()` and
`VRRenderer.drawWorld()` set `glDepthMask(true)` before their clears. Verified after the
rebuild: floor grid and pillars are present in consecutive captured frames.

## Known issues observed on the emulator

| Issue | Assessment |
|---|---|
| "System UI isn't responding" dialog appears in some captures | Emulator-side: the Android system UI runs under SwiftShader and misses its watchdog. Not an app ANR — the app process stays alive and keeps rendering. Dismiss with *Wait*. |
| ~10 fps | Software rasteriser at 2340×1080 with two 1170×1080 FBOs plus a composite pass. Not representative of a real Adreno/Mali GPU. |
| Home header copy is small at the launcher distance | Legible in `dist/hdr-crop.png` (3× crop of the final stereo capture): title, two body lines and the "Dwell is in Settings." line all render in full, none clipped. Size is a design choice, not a bug. |

## Not verified (explicit gaps)

* **No physical phone.** Everything above is emulator-only; the S25 and Realme P4 were not
  available, so real Adreno/Mali behaviour, thermal throttling and real frame rate are unknown.
* **No real head tracking.** The gyroscope/rotation-vector path was exercised only with
  `no_tracking true` (sensors ignored) or with the emulator's virtual sensors. Latency,
  drift and recentring on a real device are untested. Tracking failure recovery (device
  without a gyroscope) is implemented but not device-tested.
* **No optics.** Barrel distortion, chromatic aberration and vignette were verified as
  rendered images, not through lenses. IPD/eye-spacing on a real headset was not evaluated.
* **No headset touchpad.** The Gear VR side touchpad, back key and proximity sensor cannot
  deliver events on these phones; only synthetic key events and screen taps were used.
* **Empty media library.** The emulator has no photos or videos, so thumbnail decoding,
  paging with real content, the image viewer, 360 projection and video launch were not
  exercised with actual media.
* **Dwell selection enabled** was not timed end-to-end; only the default-off behaviour was
  confirmed.
* **Game ("Orbit Targets")** was not played through on the emulator beyond opening it.
* **Audio, Bluetooth gamepad, external keyboard** were not tested on hardware.

## Reproducing a single check

```bash
# build only
./build.sh && ls -lh dist/GearVRReborn-debug.apk

# boot, install, capture stereo + mono screenshots and the GVR log
bash toolchain/verify-floor.sh
# → dist/f-01-stereo.png, dist/f-02-stereo.png, dist/f-03-mono.png,
#   dist/f-04-stereo-again.png, dist/floor-logcat.txt

# pixel statistics per horizontal band (used to prove the missing floor)
python toolchain/analyze_shot.py dist/f-04-stereo-again.png
```

Log lines to look for (`adb logcat -s GVR:*`):

```
fbo[0]=1 status=0x8cd5 depthBits=16 size=2340x1080
screen=Home panels=8 tex=5 eyes=2340x1080/mono surf=2340x1080 fbo=1,0 vp=0,0,2340,1080 proj=0.900/1.951 fps=10.0 err=[]
```

## Media import + player verification (added after Phase 1)

Test files generated with PIL and one real H.264 MP4, pushed to `/sdcard/Pictures`
and `/sdcard/Movies`, indexed through `MEDIA_SCANNER_SCAN_FILE`, then opened in the app.
Scripts: `toolchain/verify-media.sh`, `toolchain/verify-media2.sh`.
Evidence images: `dist/f3-flat-photo.png`, `dist/f4-sbs-photo.png`,
`dist/f5-pano-photo.png`, `dist/p1-pano.png`, `dist/p2-video-flat.png`,
`dist/p2-video-360.png`, `dist/p2-video-sbs.png`, `dist/import-result.png`.

| Check | Result |
|---|---|
| Flat photo (1600×1200) on a floating screen | Pass |
| 360 photo (2048×1024 equirect) on interior sphere | Pass — correct orientation, "180deg" readable, no mirroring |
| Side-by-side photo (2048×1024) | Pass — left eye gets the left half, right eye the right half |
| Over-under photo (1024×1024) | Pass — left eye top half, right eye bottom half |
| Video (H.264 MP4, MediaPlayer → SurfaceTexture) flat | Pass — real frames, 0:00/0:05, loop |
| Video 360 sphere | Pass — frames wrap around the viewer |
| Video SBS per-eye crop | Pass — each eye shows its half |
| Import through the system picker | Pass — file copied to app storage, listed in the library, survives relaunch |
| Gallery keyboard selection (LEFT/RIGHT/UP/DOWN, ENTER) | Pass |

### Browser / WebView video (virtual-display capture)

The browser no longer draws the WebView into a Bitmap. `ui/WebCapture.kt` creates a
private virtual display (1024x640) with an `ImageReader` surface, hosts the WebView in
a `Presentation` on that display, and pushes composited RGBA frames to the panel
texture (`glTexSubImage2D`, ~30 fps cap). Because the whole display is composited by
SurfaceFlinger, hardware video layers are captured too.

| Check | Result |
|---|---|
| Local page with `<video autoplay muted loop>` | Pass — real decoded frames in VR, page text/controls correct (`dist/vd-f.png`, `dist/pg1-crop.png`) |
| `https://example.com/` (no video) | Pass — stereo page, address bar and toolbar render (`dist/vd-example.png`) |
| YouTube watch page, `m.youtube.com/watch?v=aqz-KE-bpKQ` | Pass — video frame visible in the player and advancing: 342 captured frames, ~6k changed pixels per 3 s in the player area (`dist/ytz3-crop.png`, `dist/ytm-mid.png`) |
| YouTube autoplay without a gesture | Pass — `mediaPlaybackRequiresUserGesture = false` |
| Fullscreen button | Handled through `WebChromeClient.onShowCustomView` (replaces the page on the same virtual display) |
| Fallback | If a device refuses the virtual display, the old bitmap capture path is used automatically and reported as `software=true` in the log |

Log line to watch: `browser frames=<n> shown=<n> software=false`, plus
`browser live capture: 1024x640 via virtual display`.

Not tested: DRM/Widevine playback (blocked by the platform, independent of capture),
and real-device performance (the emulator runs SwiftShader at ~10–15 fps).

### Android version matrix

| API / version | Install | Launch + stereo | Gallery / image | Video | Notes |
|---|---|---|---|---|---|
| 35 (Android 15) | Pass | Pass | Pass | Pass | Full media suite run on this image |
| 36 (Android 16) | Pass | Pass | Pass | Pass | System UI ANR dialog appears (emulator slowness), app itself fine |
| 37 (Android 17) | Pass | Pass (stereo FBOs complete, 10 fps) | Not completed | Not completed | Emulator image is unstable: system_server ANR, `input`/`settings`/`activity` services disappear and the device reboots mid-test; `screencap` also fails on this image |

No physical phone and no Gear VR headset were available for any of these runs.

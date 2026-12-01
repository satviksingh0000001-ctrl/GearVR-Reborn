# Device compatibility report

## Target devices from the brief

| | Samsung Galaxy S25 | Realme P4 |
|---|---|---|
| Android at time of writing | 15 (API 35) | 14/15 (API 34/35) |
| Gear VR headset support | **None.** Samsung lists S20 and newer as unsupported | **None** — non-Samsung, never supported |
| Samsung VR Service | Not installable | Not installable |
| Headset side touchpad / back key | **No hardware path** | **No hardware path** |
| Gyroscope + rotation vector | Present (expected) | Present on most SKUs; the app degrades gracefully if absent |
| Works in a passive VR shell | Yes, with adjustable IPD/FOV/distortion | Yes |

The app detects rather than assumes: `DeviceCompat` queries
`PackageManager.FEATURE_SENSOR_GYROSCOPE`, the presence of `TYPE_ROTATION_VECTOR` /
`TYPE_GAME_ROTATION_VECTOR`, whether `com.samsung.android.hmt.vrsvc` is installed, and whether
the model string belongs to Samsung's legacy Gear VR range (SM-G89x, SM-G93x, SM-G95x,
SM-G96x, SM-G97x, SM-N95x, SM-N9xx). Results are shown in **Settings → Device information**.

## Android OS version support (16 and 17)

The APK targets API 35 (`targetSdk 35`, `compileSdk 35`, `minSdk 26`). Android does not refuse
to install an app because its `targetSdk` is older than the platform, so it runs on newer
releases through platform compatibility behaviour. This was **measured**, not assumed:

| OS | API | Result on the emulator |
|---|---|---|
| Android 15 | 35 | Runs; stereo/mono, input, navigation verified |
| Android 16 | 36 | Runs; install `Success`, stereo FBOs `1170x1080` COMPLETE, `err=[]`, ~10 fps; screenshot `dist/a16-home.png` |
| Android 17 | 37 | Runs; install `Success`, stereo FBOs COMPLETE, nav Home→Gallery works, `err=[]`, ~10 fps. Screenshot not capturable — the API 37 emulator's `screencap` fails under SwiftShader (`Assertion failed: !rcEnc->featureInfo()->hasReadColorBufferDma`), an emulator encoder limitation, not an app fault |

Things to know about these releases:

* **Orientation / resizability restrictions are ignored only on large screens.** Android 16
  ignores these for apps targeting 36+, and Android 17 removes the opt-out for apps targeting
  37, but only on displays with smallest width ≥ 600 dp. A phone is ~411 dp wide, so the
  landscape lock still applies. In desktop mode or on an external display the system may
  force a window shape; that has not been tested and would letterbox or distort the stereo pair.
* **Edge-to-edge is enforced**, but the activity is already immersive full-screen, so no insets
  handling is needed.
* **Google Play:** from 31 August 2026 new apps and updates must target API 36 or higher.
  Sideloading/ADB installs are unaffected. Bumping `targetSdk` to 36 needs the platform-36 SDK
  in `.toolchain/` (one `sdkmanager` download) and a re-test.
* Sensors, GLES 2.0, MediaStore permissions and key handling used here are unchanged in 16/17.

Note on first launch on a fresh install: Android shows its "swipe down to exit full screen"
immersive-mode confirmation, which holds window focus, so injected key events go to that bubble
instead of the app until it is dismissed (`adb shell settings put secure immersive_mode_confirmations confirmed`).

## Behaviour by capability

| Capability | Behaviour |
|---|---|
| Rotation vector present | Full 3-DoF head tracking, smoothed |
| Only game rotation vector | Tracking works, yaw drifts slowly (no magnetometer); recentre with long press / `R` |
| No fused orientation | Fixed forward view; screens can still be driven with taps/swipes (mono mode is comfortable) |
| Legacy Gear VR phone + Samsung VR Service | Any events the headset/dock delivers arrive as normal touch/key events and are mapped to tap/swipe/back |
| Modern phone | Gaze + dwell, screen taps, Bluetooth remote, keyboard, gamepad |

## Documented hardware limitations

1. **The headset touchpad cannot be made to work on the target phones.** It is not a
   Bluetooth device and has no driver of its own; Samsung's service synthesised its events
   and that service is discontinued and unsupported on S20-and-later hardware. No
   third-party app can restore it.
2. **Proximity sensor / auto-pause when the headset is removed** cannot be read for the same
   reason. The app keeps the screen awake while running instead, and relies on the Back key
   or the system to leave.
3. **Volume keys** are not remapped; the platform owns them.
4. **No lens/QR calibration database.** Distortion, IPD and FOV are user-adjustable
   (Settings) with sensible defaults rather than read from a per-viewer profile.
5. **Display refresh rate** is not locked. The renderer is vsync-driven
   (`RENDERMODE_CONTINUOUSLY`); frame pacing follows the device compositor.
6. **Thermal throttling** on long sessions is a device property; the app allocates no
   background work and drops to a static scene when idle, which is the practical mitigation.

## Measured display data

`DeviceCompat.readDisplay()` records `widthPixels × heightPixels`, `densityDpi` and refresh
rate at startup and prints them in the device information screen, so the numbers come from
the actual device rather than an assumption.

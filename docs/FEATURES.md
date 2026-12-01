# Feature status — Phase 1

"Done" means implemented and reachable in the shipped build. Honest about the rest.

## Done

| Area | Feature |
|---|---|
| Rendering | OpenGL ES 2.0 renderer written from scratch; per-eye framebuffers; barrel-distortion + chromatic-aberration + vignette composite; adjustable IPD, FOV, distortion |
| Tracking | Rotation-vector head tracking; display-rotation aware; smoothing; yaw recentre; 180° flip option; graceful degradation without a gyroscope |
| Home | Curved carousel of 6 floating app cards in a 3D room; gaze cursor + dwell ring; smooth selection animation; halo lighting; animated star field |
| Themes | 5 environments (Classic Home, Neon Grid, Living Room, Orbital, Abyss) with distinct sky gradients, floor/grid palettes, accents, fog density, object sets (pillars / planet / stars); persisted across restarts |
| Input | Tap / swipe ×4 / long press / back / recentre / menu via touch, DPAD, ENTER, gamepad A/B; gaze cursor; dwell selection with cooldown is available in Settings and is **off by default** (tap/ENTER is primary) |
| Gallery | MediaStore images, paged 3×3 wall, progressive thumbnail loading, curved layout, permission flow incl. re-request, keyboard/touch selection, **Import** button (system file picker, copies into app storage, survives restarts, no storage permission needed) |
| Image viewer | Full-resolution (sampled to 1800 px) view in four layouts — **flat**, **360 equirectangular** (exact atan/acos projection on an interior sphere), **side-by-side** and **over-under** (one half per eye, cropped in the shader); UP cycles the layout, zoom toggle for flat |
| Videos | In-VR player: `MediaPlayer` → `SurfaceTexture` → `GL_TEXTURE_EXTERNAL_OES`; flat 2D, 360 sphere, SBS and over-under per-eye modes; play/pause, ±10 s seek, restart, loop, live time/status |
| Browser | System WebView (Chromium) run on a private **virtual display** and read back through **ImageReader** into a GL texture: address bar, typing via the system keyboard, gaze cursor, click on the page, scroll, back/forward/reload, YouTube start page, any http/https site |
| Browser video | Real moving video in VR — WebM/MP4/YouTube all composite through SurfaceFlinger, so hardware-decoded video frames are captured and shown on the panel; fullscreen button handled (`onShowCustomView`), media autoplay enabled |
| Settings | Environment, stereo/mono, lens distortion, eye spacing, field of view, dwell time (Off / 1.4 s / 2.0 s), reticle, flip tracking, recentre, tracking status, device information, reset, version — all functional |
| Games | Playable original demo "Orbit Targets" (60 s, gaze/dwell shooting, score, restart) |
| Info | Paginated text screens; device report built from live capability queries |
| Ops | Standalone `build.sh` produces a signed debug APK; Gradle project for Android Studio; no third-party dependencies |

## Partial / deliberately limited

| Feature | Status |
|---|---|
| WebView DRM video | Netflix/Disney+/Prime and other Widevine-protected players stay black: the emulator build has no Widevine module and the platform blocks secure surfaces, which is independent of the capture path. |
| Browser capture rate | Capped at ~30 fps (frames are dropped when the consumer is busy). SwiftShader emulators run nearer 10–15 fps; real devices are GPU-composited and faster. |
| Stereo 360 | SBS/OU is implemented for flat media; a combined “stereo 360” (SBS equirect) is not split per eye. |
| Gallery paging | Simple page flip, no free scrolling, no folders/albums. |
| Game | One demo, no persistence, no audio. |

## Verification status

Everything below was verified on an Android 15 x86_64 emulator (SwiftShader software GL);
no physical phone, no real gyroscope and no lens optics were available. See
`docs/TESTING.md` for the exact commands, measurements and the list of unchecked items.

## Not implemented (and why)

| Requested | Reality |
|---|---|
| Gear VR side touchpad, back key, proximity sensor | Impossible on the target phones — hardware/driver path removed by Samsung after the S10. Gaze + dwell and generic key/touch input replace it. |
| Oculus Home parity (store, library, social, parties) | Would require Oculus services and accounts; out of scope and against the brief's "independent operation". |
| Google account sign-in | Deliberate omission: an offline local-media app has nothing to sync, and it would add Play Services plus an OAuth client. Guest-only by design. Accounts can be added later without touching the renderer. |

| Applications | Same. No APK launcher in Phase 1. |
| Third-party VR games | None bundled — redistribution is not permitted. One original demo instead. |

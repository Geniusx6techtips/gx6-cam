# GX6 Cam

Full-quality native camera for Android. Shoot at your phone's best, then
share the **original file** to any app — TikTok, Instagram, YouTube Shorts,
WhatsApp, anything — so the only compression is the one that app does on
upload. No in-app-camera preview recording, no recompression by GX6 Cam.

**By GeniusX6 (Adhip Pandey) — free, unlimited.** No accounts, no ads,
no watermarks, no feature locks.

## Features (v1.3)

- Native Kotlin + Camera2, zero dependencies (no CameraX/AndroidX), ~900 KB APK
- Dark GX UI (red / green / black), TextureView preview at the highest
  stream the camera offers (falls back to a 1080p preview only if the
  phone can't run max preview + max capture together — capture stays full size)
- Photo at maximum JPEG size; video at 4K (3840×2160, up to ~45 Mbps)
  where supported, otherwise the camera's largest size, H.264 + AAC audio
- Clean minimal viewfinder (original GX6 design): top icons
  (flash/HDR/grid/colour/settings), **lens pills**, mode carousel,
  big shutter, gallery thumbnail, flip — everything else in Settings
- **Lens scan**: finds every real physical lens, starts on the best
  main lens (1x), clean pill bar (.6 1x 2 3 5 10). Lenses the phone
  hides behind the logical camera (Samsung physical IDs are not in
  `cameraIdList` and cannot be opened) are reached via
  `CONTROL_ZOOM_RATIO` on the main camera — the HAL switches the
  physical lens itself — with silent auto-fallback, no error toast
- **Megapixel selector**: scans the JPEG sizes each lens really
  supports — including ultra-high-resolution sensor sizes (200 MP
  class) where Android exposes them — and offers a clean ladder
  (e.g. 200 / 50 / 12 MP) with aspect options (Full / 4:3 / 16:9 /
  1:1 as supported). Selector sits at the **top** of the viewfinder
  (200M 50M 24M 12M, selected highlighted, tap switches); choice
  remembered per lens.
- **Device-scan recommendation**: model, lenses and MP options are
  scanned and GX6 Cam recommends a balanced setup (24M balanced
  where offered — 200M max detail stays one tap away — best main
  lens 1x, Natural colour) as a first-launch card and in Settings,
  one-tap **Apply Recommended**, choice remembered
- Modes: **Slo-mo · Video · Photo · Portrait · Night · Webcam**
  - *Webcam* = native **USB UVC only** (no Wi-Fi/browser streaming):
    plug into a PC, tap the USB notification, choose **Webcam** —
    Windows sees a standard UVC camera with its built-in driver,
    nothing to install on the PC. GX6 Cam detects support
    (Android 14+ DeviceAsWebcam), shows live USB state and exact
    steps, and releases the camera when webcam mode starts. Honest
    limit: switching the USB function is a system job no normal app
    can do or add where the maker disabled it. Galaxy S26 / One UI
    8.5 supports it natively: up to 1080p60 on Windows, 720p30 on
    Mac, video only (use the PC mic), front/rear + 0.6x/1x/2x + HD
    toggle in the system webcam preview.
  - *Slo-mo* = real constrained high-speed capture (120/240 fps)
    where the lens supports it, else 60 fps — the app says which
  - *Portrait* = Natural colour profile + centre 4:5 crop guide and crop.
    Honest: no synthetic background blur.
  - *Night* = ~1/10s exposure with ISO capped at 800 on phones that expose
    manual sensor control; otherwise auto-exposure + high-quality noise
    reduction. The app tells you which one your phone got.
- Tap to focus/expose, pinch (or double-tap) to zoom, rule-of-thirds grid,
  flash Off/Auto/On (torch in video), front/back flip
- White-balance lock toggle and exposure-compensation (EV) slider, both
  driven by the camera's real reported ranges
- Colour profiles — **Natural / Vivid / Native** — applied to preview and
  photos (`colour/ColourProfiles.kt`). Native saves the sensor JPEG
  byte-for-byte. Video records native colour (MediaRecorder has no
  colour-matrix stage without a GL pipeline; not faked).
- Gallery thumbnail of the last capture (tap = view, long-press =
  share full-quality original via FileProvider)
- Saves to `DCIM/GX6Cam` / `Movies/GX6Cam` in the gallery; the share
  original lives in the app folder and is served read-only
- Settings: colour profile, photo quality (100/95/88), video quality
  (4K Max / 4K / 1080p), all persisted
- Device auto-detect: model, Android version, screen, and the selected
  camera's real capabilities (max photo/video, zoom, focal length,
  aperture, flash, OIS, manual sensor, RAW) shown in Settings
- Permissions: camera required; microphone only for video sound (video
  records silent without it); storage permission only on Android 9 and older

## Colour science — the iPhone look, honestly

![GX6 Cam icon sheet](demo/icon-sheet.png)

The profiles aim at the iPhone *look* — natural skin, warm whites,
soft highlights — instead of the punchy, over-saturated,
over-sharpened default on many Android phones (Samsung's "pop"
especially). Pipeline (`colour/ColourProfiles.kt`):

1. **4×5 colour matrix** — saturation around Rec. 709 luma (Natural
   0.86, Vivid 1.12), a red-row mix toward green that protects skin
   tones from going magenta/red, a smaller blue-row mix that calms
   sky pop, and warm-white gains (Natural R ×1.025, B ×0.965, so
   neutral grey 128 → 136/133/129: warm, not yellow).
2. **Tone-curve LUT** (256 entries per channel) — lifted shadows
   (Natural black → 9) so dark areas keep detail instead of crushing,
   and highlight roll-off (white → 249, slope < 1 near white) so
   bright areas compress gently instead of clipping flat.
3. **No sharpening pass, ever.** Part of the harsh Android look is
   aggressive edge sharpening; GX6 Cam adds none of its own.

Example, Natural: skin (198, 134, 105) → (193, 141, 114); neon green
(0, 200, 0) → (41, 194, 32). Asserted in `tests/ColourProfilesTest.kt`
— 47 pure-JVM checks, run `./tests/run-tests.sh`. The live preview
applies the colour matrix; the saved photo gets matrix + tone curve,
so the saved photo is the reference.

### Honest limits

- **This is not Apple's ISP, and cannot be.** The iPhone look comes
  from the whole chain — sensor, lens, exposure/white-balance
  metering, multi-frame HDR, noise reduction, Apple's tone mapping.
  GX6 Cam transforms pixels your phone already produced: it gets the
  colour character much closer, but cannot recover clipped detail,
  undo noise-reduction smearing, or match iPhone HDR in extreme
  backlight.
- **Skin-tone protection is approximate.** A 4×5 matrix is global; it
  cannot select skin hues like a 3D LUT or HSL-selective edit. We
  desaturate red purity instead — effective, not face-aware.
- **Android cannot replace other apps' cameras.** GX6 Cam can be your
  default camera app, but Instagram/WhatsApp/banking apps use their
  own in-app camera — no third-party app can swap itself in there.
  Shoot in GX6 Cam, then share the original file (that's the point of
  the Share button).
- **Baked-in sharpening stays.** We add none; we can't un-sharpen what
  the phone's ISP already did. RAW/DNG would bypass more of the
  phone's processing — roadmap, not a v1 claim (Settings shows whether
  your camera exposes RAW).

## GX6 Camera Layer SDK

`sdk/` is the reusable camera layer for other GX6 apps
(`GxCameraLayer.kt`): profile application, highest-stream capture
config picking, and share-intent building, so every GX6 app produces
photos that look like they came from the same hand. See
[`sdk/README.md`](sdk/README.md).

## The GX6 ecosystem

GX6 Cam is one app in a family by GeniusX6 (Adhip Pandey): one design
system (black surfaces, GX red, GX green), one shared camera layer,
and a free, accountless identity ("GX6 ID") based on a key on your
device instead of a username/password on someone's server. The suite:
**GX6 Remote** (control your PC), **GX6 Cam** (this app), **GX6
Connect** (phone-to-phone calling), **WatchTower** (home-server
watch), **GX6 Turbo** (fast local AI), **GX6 Assistant** (offline
assistant), **GX6 Video Editor**. Sync, where an app needs it, is
end-to-end encrypted with self-hosting first-class — your data on
your hardware. Roadmap: a GX6 launcher first, then a custom ROM
based on AOSP/LineageOS, limits stated plainly (banking apps, Play
Protect, Widevine, device support). Full design:
**[ECOSYSTEM.md](ECOSYSTEM.md)**.

## Build

No Gradle/Android Studio needed — JDK 17 + Kotlin + Android SDK 34:

```sh
./build-apk.sh
# -> app/build/outputs/apk/debug/app-debug.apk
```

In this workspace the script defaults to `../.toolchains/`; elsewhere set
`JAVA_HOME`, `KOTLINC` and `ANDROID_SDK_ROOT`. Gradle files are included
for Android Studio (`com.geniusx6.gx6cam`, version 1.3, code 4, minSdk 26,
targetSdk 34).

Release signing: see `SIGNING.md`.

## Layout

```
app/src/main/java/com/geniusx6/gx6cam/
  MainActivity.kt          UI + Camera2 engine (preview/photo/video/modes)
  GxFileProvider.kt        read-only FileProvider for full-quality shares
  camera/DeviceInfo.kt     device + camera capability auto-detect
  camera/PhotoSizes.kt     megapixel/aspect selector logic
  camera/UsbWebcam.kt      USB UVC webcam detection + steps
  colour/ColourProfiles.kt Natural / Vivid / Native colour science
  ui/GxTheme.kt            GX design tokens + view factories
  ui/CameraOverlayView.kt  grid, focus ring, Portrait crop guide
sdk/                       GX6 Camera Layer SDK (see sdk/README.md)
tests/                     pure-JVM colour/SDK tests (./tests/run-tests.sh)
tools/generate_icon.py     launcher icon + demo/icon-sheet.png generator
ECOSYSTEM.md               GX6 ID, app suite, sync, launcher/ROM roadmap
```

Regenerate icons: `python3 tools/generate_icon.py` (Pillow).
Changes: [CHANGELOG.md](CHANGELOG.md). Licence: MIT, [LICENSE](LICENSE).

Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.

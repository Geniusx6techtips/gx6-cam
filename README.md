# Lens GX6

**Same app, new name Lens GX6** — formerly GX6 Cam. The package
(`com.geniusx6.gx6cam`), signing key, GitHub repo (`gx6-cam`) and
update asset name (`gx6-cam-vX.Y-release.apk`) are unchanged, so
v1.5 installs in place over GX6 Cam and keeps your settings and
media. Icon and credit are unchanged: GeniusX6 (Adhip Pandey).

![Lens GX6 icon](demo/icon-512.png)

Full-quality native camera for Android. Shoot at your phone's best, then
share the **original file** to any app — TikTok, Instagram, YouTube Shorts,
WhatsApp, anything — so the only compression is the one that app does on
upload. No in-app-camera preview recording, no recompression by Lens GX6.

**By GeniusX6 (Adhip Pandey) — free, unlimited.** No accounts, no ads,
no watermarks, no feature locks.

> Lens GX6 by GeniusX6 (Adhip Pandey) is an independent, unofficial
> app. It is not affiliated with, endorsed by, or sponsored by
> Apple, Google, Samsung, or any other company named here. All
> product and company names are trademarks of their respective
> owners and are used only to describe compatibility.

## Features (v1.5)

- Native Kotlin + Camera2, no third-party app libraries (no
  CameraX/AndroidX; the Kotlin standard library is bundled — see
  [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md)), ~900 KB APK
- **New name (v1.5)**: same app, new name **Lens GX6** (formerly
  GX6 Cam) — in-place update, settings and media kept.
- **Professional polish (v1.5)**: GX design system throughout —
  consistent bars, cards, buttons, type and spacing; 48dp touch
  targets and screen-reader labels; honest loading / empty / error
  states (Opening camera indicator, plain-English error card with
  Retry, clear no-captures state); one-time dismissible tips
  (**Got it** / **Show next time**, reset in Settings → Help);
  subtle animations that respect reduce-motion. Settings is tidied
  into cards with **Appearance** (System / Dark / Light for
  settings, cards and dialogs — the viewfinder stays dark over the
  live preview), Help, What's new, About and licences. Camera,
  updater and privacy behaviour unchanged from v1.4.
- Dark-first GX UI (red / green / gx-black), TextureView preview at the highest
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
  scanned and Lens GX6 recommends a balanced setup (24M balanced
  where offered — 200M max detail stays one tap away — best main
  lens 1x, Natural colour) as a first-launch card and in Settings,
  one-tap **Apply Recommended**, choice remembered
- Modes: **Slo-mo · Video · Photo · Portrait · Night · Webcam**
  - *Webcam* = native **USB UVC only** (no Wi-Fi/browser streaming):
    plug into a PC, tap the USB notification, choose **Webcam** —
    Windows sees a standard UVC camera with its built-in driver,
    nothing to install on the PC. Lens GX6 detects support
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
- Saves to `DCIM/GX6Cam` / `Movies/GX6Cam` in the gallery (folder
  names unchanged from GX6 Cam, so old and new captures stay
  together); the share
  original lives in the app folder and is served read-only
- Settings: colour profile, photo quality (100/95/88), video quality
  (4K Max / 4K / 1080p), all persisted
- Device auto-detect: model, Android version, screen, and the selected
  camera's real capabilities (max photo/video, zoom, focal length,
  aperture, flash, OIS, manual sensor, RAW) shown in Settings
- **In-app updates (v1.4)**: background GitHub Releases check at most
  once every 6 hours (never while recording), update prompt with the
  changelog summary, in-app download, one Android Install tap.
  Settings → **Updates** for a manual check, **What's new** for the
  changelog. See [Download & updates](#download--updates).
- Permissions: camera required; microphone only for video sound (video
  records silent without it); storage permission only on Android 9 and
  older; internet + install-packages only for the in-app updater
  (below)

## Download & updates

Get the latest version from GitHub Releases:

**https://github.com/Geniusx6techtips/gx6-cam/releases/latest**

1. Download `gx6-cam-vX.Y-release.apk` (the newest version) on your
   Android phone. Optionally check it against `SHA256SUMS.txt` from
   the same release — the SHA-256 of the file you downloaded must
   match.
2. Tap the downloaded file. Android will ask you to allow installs
   from your browser/files app once ("Install unknown apps") — allow
   it, then tap **Install**. Lens GX6 is not on Google Play (yet), so
   this one-time OK is normal for a sideloaded app. Play Protect may
   also show an "unknown app" warning; release signing alone does not
   remove it. Only install if the checksum matches.

Android 8.0 or newer. Free and unlimited, no ads, no account.

### Updates

From v1.4, Lens GX6 updates itself from GitHub Releases:

- In the background it checks for a newer version at most once every
  6 hours, after the viewfinder is already up and never while you're
  recording — it never blocks preview, capture or video, and stays
  silent unless an update is found. Tapping **Later** on an update
  prompt stops that version prompting again.
- Any time, **Settings → Updates → Check for updates** checks
  straight away and shows your current version and the result.
  **Settings → What's new** shows the changelog.
- When an update is found you see the new version and a short summary
  of the release notes (the changelog for that version). **Download
  & install** downloads the APK inside the app (with progress), then
  Android asks you to tap **Install** once. That one tap is an Android
  rule: sideloaded apps cannot install silently, and that's a good
  thing.
- The first time, Android may also ask you to allow Lens GX6 to
  install apps ("Allow from this source"). Allow it once and the
  install continues where it left off; you can turn it off again any
  time in Android Settings. Updates keep your settings and media —
  no need to uninstall.
- No internet, GitHub rate-limiting, or a release with no APK
  attached: background checks stay silent, and a manual check tells
  you plainly what happened.

Publishing a new version (tag, asset name, checksums, signing) is
documented step by step in [RELEASING.md](RELEASING.md).

## Privacy

- **Your photos and videos never leave your phone** unless you share
  them yourself. Lens GX6 has no accounts, no tracking and no
  analytics.
- Internet (added in v1.4) is used **only** to check GitHub Releases
  for a newer Lens GX6 and to download that update. The check sends
  nothing about you or your phone beyond what any web request sends
  (the app name/version in the User-Agent, e.g. `Lens-GX6/1.5`).
- The install permission exists only so Android can show its install
  prompt for a downloaded Lens GX6 update; you can revoke it any time
  in Android Settings.
- Camera is required to shoot; the microphone is only for video
  sound (video records silent without it); storage permission is
  only requested on Android 9 and older.

## Colour science — GX Natural colour, honestly

The GX Natural profile aims for a natural colour character —
natural skin, warm whites, soft highlights — instead of the punchy,
over-saturated, over-sharpened default on many Android phones
(Samsung's "pop" especially). Pipeline (`colour/ColourProfiles.kt`):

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
   aggressive edge sharpening; Lens GX6 adds none of its own.

Example, Natural: skin (198, 134, 105) → (193, 141, 114); neon green
(0, 200, 0) → (41, 194, 32). Asserted in `tests/ColourProfilesTest.kt`
— 47 pure-JVM checks, run `./tests/run-tests.sh`. The live preview
applies the colour matrix; the saved photo gets matrix + tone curve,
so the saved photo is the reference.

### Honest limits

- **This is a colour transform, not a new image processor.** GX
  Natural aims for a natural colour character comparable to what
  flagship phones produce, but any phone's final photo comes from
  its whole chain — sensor, lens, exposure/white-balance metering,
  multi-frame HDR, noise reduction and tone mapping. Lens GX6
  transforms pixels your phone already produced: it gets the colour
  character much closer, but cannot recover clipped detail, undo
  noise-reduction smearing, or match another phone's HDR in extreme
  backlight.
- **Skin-tone protection is approximate.** A 4×5 matrix is global; it
  cannot select skin hues like a 3D LUT or HSL-selective edit. We
  desaturate red purity instead — effective, not face-aware.
- **Android cannot replace other apps' cameras.** Lens GX6 can be your
  default camera app, but Instagram/WhatsApp/banking apps use their
  own in-app camera — no third-party app can swap itself in there.
  Shoot in Lens GX6, then share the original file (that's the point of
  the Share button).
- **Baked-in sharpening stays.** We add none; we can't un-sharpen what
  the phone's ISP already did. RAW/DNG would bypass more of the
  phone's processing — roadmap, not a v1 claim (Settings shows whether
  your camera exposes RAW).

## Lens GX6era Layer SDK

`sdk/` is the reusable camera layer for other GX6 apps
(`GxCameraLayer.kt`): profile application, highest-stream capture
config picking, and share-intent building, so every GX6 app produces
photos that look like they came from the same hand. See
[`sdk/README.md`](sdk/README.md).

## The GX6 ecosystem

Lens GX6 is one app in a family by GeniusX6 (Adhip Pandey): one design
system (black surfaces, GX red, GX green), one shared camera layer,
and a free, accountless identity ("GX6 ID") based on a key on your
device instead of a username/password on someone's server. The suite:
**GX6 Remote** (control your PC), **Lens GX6** (this app,
formerly GX6 Cam), **GX6
Connect** (phone-to-phone calling), **GX6 Sentinel** (home-server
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
for Android Studio (`com.geniusx6.gx6cam`, version 1.5, code 6, minSdk 26,
targetSdk 34).

Release signing: see `SIGNING.md`.

## Layout

```
app/src/main/java/com/geniusx6/gx6cam/
  MainActivity.kt          UI + Camera2 engine (preview/photo/video/modes)
  GxFileProvider.kt        read-only FileProvider for full-quality shares
  update/UpdateLogic.kt    version compare + GitHub release parsing (tested)
  update/Updater.kt        GitHub check + APK download (framework only)
  update/ApkProvider.kt    serves the update APK to Android's installer
  update/Changelog.kt      in-app What's new entries
  camera/DeviceInfo.kt     device + camera capability auto-detect
  camera/PhotoSizes.kt     megapixel/aspect selector logic
  camera/UsbWebcam.kt      USB UVC webcam detection + steps
  colour/ColourProfiles.kt Natural / Vivid / Native colour science
  ui/GxTheme.kt            GX design tokens + view factories
  ui/Tips.kt               one-time tip logic (tested)
  ui/CameraOverlayView.kt  grid, focus ring, Portrait crop guide
sdk/                       Lens GX6era Layer SDK (see sdk/README.md)
tests/                     pure-JVM colour/SDK tests (./tests/run-tests.sh)
tools/generate_icon.py     previous launcher-icon generator (see note in file)
ECOSYSTEM.md               GX6 ID, app suite, sync, launcher/ROM roadmap
```

Launcher icon: the GX6 family icon (white aperture ring, violet
blades, red "6" chip on gx-black), drawn with code as original GX6
artwork; the mipmaps under `app/src/main/res/mipmap-*/` and
`demo/icon-512.png` are its exports.
Changes: [CHANGELOG.md](CHANGELOG.md). Releasing: [RELEASING.md](RELEASING.md).
Licence: MIT, [LICENSE](LICENSE). Third-party notices:
[THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

## Legal

Lens GX6 by GeniusX6 (Adhip Pandey) is an independent, unofficial
app. It is not affiliated with, endorsed by, or sponsored by Apple,
Google, Samsung, TikTok, Instagram, WhatsApp, YouTube, or any other
company named here. All product and company names are trademarks of
their respective owners and are used only to describe compatibility
— for example, that Lens GX6 runs on Samsung Galaxy phones, or that
you can share an original file to a named app. Apple and iPhone are
trademarks of Apple Inc., registered in the U.S. and other
countries and regions. Android is a trademark of Google LLC.
Samsung and Galaxy are trademarks of Samsung Electronics. Windows
is a trademark of Microsoft.

Name protection is separate from the code licence: the MIT licence
grants rights to the *code*, not to the *name*. "Lens GX6"
(formerly "GX6 Cam") and the GeniusX6 name identify this project
and its official releases; forks and commercial redistributions
must not present themselves as Lens GX6 or GX6 Cam, or imply
endorsement by GeniusX6 (Adhip Pandey).

Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.

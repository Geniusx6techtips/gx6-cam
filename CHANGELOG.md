# Lens GX6 — changelog

Created by GeniusX6 (Adhip Pandey). Free and unlimited.

## 1.5 — 2026-12-30

**Same app, new name Lens GX6** (formerly GX6 Cam). Display name
only: package (`com.geniusx6.gx6cam`), release signing key, GitHub
repo (`gx6-cam`) and updater asset (`gx6-cam-vX.Y-release.apk`) are
unchanged, so this installs in place over GX6 Cam and keeps
settings and media. Icon unchanged; credit GeniusX6 (Adhip Pandey).
Entries below 1.5 keep the old name they shipped under.

Professional polish. GX design system throughout: consistent bars,
cards, buttons, type scale and 4dp spacing; one primary (red) action
per surface, green only for healthy/go/selected; 48dp minimum touch
targets everywhere (top icons, lens pills, megapixel bar, mode
carousel, chips, slider) with selected state and plain-English
labels for screen readers, live-region status announcements, and
dynamic shutter description (Take photo / Start recording / Stop).

Settings tidied into cards: Recommended, This phone, Lenses,
Controls, Photo size, USB webcam, Colour, Quality, **Appearance**
(System / Dark / Light for settings, cards and dialogs — the
viewfinder HUD stays dark glass over the live preview in both
appearances), **Help**, Honest modes, Updates, What's new (now
cards), About and Open-source licences in their own cards, version
in the header.

Honest states: "Opening camera…" loading pill (spinner + words),
loading cards while lenses/photo sizes scan, empty states for the
gallery thumbnail and Share-last-capture, and a plain-English error
card with **Retry** when the camera is busy, not found, the session
fails or video setup is refused — no raw error codes as the main
message. One-time dismissible tips over the viewfinder (lenses,
megapixels, focus/zoom, share-original, privacy): **Got it**
dismisses for good, **Show next time** brings the tip back next
launch; one per launch, never while recording or over a sheet;
reset any time in Settings → Help. Subtle fade/rise sheet and card
animations, press feedback and thumbnail fade-in, all respecting
the system reduce-motion setting.

Camera function, in-app updater and privacy are unchanged: internet
is still used only for the GitHub update check/download, no
tracking, no analytics, no accounts, and photos/videos never leave
the phone unless you share them. Tip logic unit-tested
(`tests/TipsTest.kt`).

## 1.4 — 2026-12-29

In-app updates: GX6 Cam now checks GitHub Releases for a newer
version in the background (at most once every 6 hours, after the
viewfinder is up, never while recording) and only speaks up when one
is found. The prompt shows the new version and a summary of the
release notes with **Download & install** / **Later**; the APK
downloads inside the app with progress, then Android asks you to tap
Install once (sideloaded apps cannot install silently). Settings
gains an **Updates** section (current version, manual **Check for
updates**) and a **What's new** changelog. Only the established
`gx6-cam-vX.Y-release.apk` asset is ever picked. Offline, GitHub
rate-limiting or a release with no APK: background checks stay
silent, a manual check says plainly what happened.

Also in 1.4: new GX6 family icon (white aperture ring, violet
blades, red "6" chip on gx-black — same app, same settings, updates
keep working), GX Natural colour wording throughout, a
non-affiliation disclaimer in the README, release notes and
Settings → About, and `THIRD-PARTY-LICENSES.md` with an in-app
open-source licences entry (the bundled Kotlin standard library is
Apache-2.0; the dependency wording now states this plainly).

Privacy change, stated plainly: this adds the INTERNET and
REQUEST_INSTALL_PACKAGES permissions. Internet is used **only** to
check GitHub for updates and download them — no tracking, no
analytics, no accounts, and photos/videos never leave the phone
unless you share them. Camera, microphone (video sound), vibrate and
pre-Android-10 storage permissions are unchanged. Publish flow for
future versions is documented in `RELEASING.md`; checksums in
`SHA256SUMS.txt`. Updater logic unit-tested
(`tests/UpdateLogicTest.kt`).

## 1.3 — 2026-12-27

Samsung lens fix: physical lens IDs behind the logical multi-camera
are not in `cameraIdList` and cannot be opened directly (tapping 3x
threw CAMERA_DISCONNECTED "No camera device with ID \"6\""). GX6 Cam
now only ever opens IDs in `cameraIdList`; hidden lenses (.6/3/5) are
reached via `CONTROL_ZOOM_RATIO` on the logical main camera (crop
fallback), with clean .6 1x 2 3 5 10 pill bar (2x/10x zoom stops only
where the HAL zoom range covers them) and silent auto-fallback — no
error toast. Megapixel selector moved to the TOP of the viewfinder
(200M 50M 24M 12M — real supported sizes only, selected highlighted,
tap switches). New device-scan recommendation: model + lenses + MP
options scanned, recommends balanced MP (24M where offered, 200M max
detail one tap away), best main lens 1x and Natural profile, shown
as a first-launch card and in Settings with one-tap Apply
Recommended; choice remembered.

## 1.2 — 2026-12-27

Megapixel selector: scans the JPEG sizes each lens really supports
(including ultra-high-resolution sensor sizes, e.g. 200 MP where
Android exposes them), shows a clean ladder (200 / 50 / 12 MP style)
with aspect options (Full / 4:3 / 16:9 / 1:1 as supported), default
largest = best quality, choice remembered per lens, MP pill in the
viewfinder. USB WEBCAM mode: native UVC only — no Wi-Fi/browser
streaming. Detects Android 14+ DeviceAsWebcam support
(ro.usb.uvc.enabled / system service), live USB state, releases the
camera when webcam mode starts, exact steps + USB settings shortcut.
Honest: switching to UVC is a system function no normal app can do;
Galaxy S26 / One UI 8.5 supports it natively (plug in, tap USB
notification, choose Webcam; Windows inbox UVC driver, up to
1080p60, video only). Logic unit-tested (`tests/PhotoSizesTest.kt`).

## 1.1 — 2026-12-27

Clean viewfinder redesign (original GX6 design, no third-party
assets): slim top icon bar (flash / HDR / grid / colour /
settings), lens pills, mode carousel
SLO-MO · VIDEO · PHOTO · PORTRAIT · NIGHT, big shutter, gallery
thumbnail, flip. The app now scans every real physical lens on the
phone, starts on the best main lens as 1x, and maps .6 / 2 / 3 / 5
pills to the actual ultra-wide/tele hardware (logical main for 1x,
honest fallback if a phone refuses direct physical access). HDR scene
toggle where the lens supports it; SLO-MO uses real constrained
high-speed capture (120/240 fps) where supported, else 60 fps and
says so. Settings sheet reorganised: lenses, controls (HDR/grid/WB/EV),
colour, quality, device scan. Lens logic unit-tested
(`tests/LensScannerTest.kt`).

## 1.0 — 2026-12-27

First release.

- Native Kotlin + Camera2 camera, no third-party app libraries:
  Photo, Video
  (4K where supported), Portrait (Natural colour + 4:5 guide/crop, no
  fake blur), Night (manual slow exposure where the phone allows,
  honest fallback otherwise).
- Maximum-size capture; original-file sharing via FileProvider so the
  only compression is the receiving app's.
- Colour science (`ColourProfiles.kt`): Natural / Vivid / Native
  GX Natural colour profiles — 4×5 matrix (calmer saturation, skin-tone
  protection, warm whites) + tone-curve LUT (lifted shadows,
  highlight roll-off), no added sharpening. Native saves the sensor
  JPEG byte-for-byte.
- GX6 Camera Layer SDK (`sdk/`): reusable profile application,
  highest-stream capture config, share-intent builder for other GX6
  apps.
- GX lens launcher icon (red/green aperture on gx-black), adaptive +
  legacy sizes, generated by `tools/generate_icon.py`.
- Pure-JVM test suite: 47 checks over colour + SDK
  (`./tests/run-tests.sh`).
- Docs: honest limits in README, ecosystem design in ECOSYSTEM.md
  (GX6 ID, app suite, E2E/self-host sync, launcher → AOSP/LineageOS
  ROM roadmap), signing in SIGNING.md, MIT licence.

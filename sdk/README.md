# Lens GX6era Layer SDK

**Created by GeniusX6 (Adhip Pandey)** · Free and unlimited · MIT licence

The shared camera layer for GX6 apps: one colour pipeline, one
capture-size policy and one share-sheet builder, so Lens GX6, GX6
Connect, the GX6 Video Editor and anything after them produce photos
that look like they came from the same hand. See
[../ECOSYSTEM.md](../ECOSYSTEM.md) for where this fits.

No third-party app libraries (the Kotlin standard library is
bundled in the app — see
[../THIRD-PARTY-LICENSES.md](../THIRD-PARTY-LICENSES.md)). No
account, no licence check, no network call, no analytics —
everything runs on-device.

## What's in it

`src/main/java/com/geniusx6/gx6cam/sdk/GxCameraLayer.kt`:

| API | What it does |
|---|---|
| `GxCameraLayer.applyProfile(bitmap, profile)` | Natural/Vivid/Native colour (matrix + tone-curve LUT, no sharpening). Returns a new bitmap; source untouched. |
| `applyProfileToPixels(pixels, profile)` | Same, pure packed-ARGB, JVM-testable. |
| `nextProfile` / `profileFromName` / `profileLabel` | UI cycling, persistence parsing (unknown → Natural), plain-English labels. |
| `pickHighestStream(sizes, maxPixels?, targetAspectRatio?)` | Highest-resolution stream; optional memory cap and aspect tie-break. Overloads for `CaptureSize` lists and Camera2 `Size` arrays. Empty list → `null` (let the camera stack choose). |
| `recommendedCaptureConfig(sizes, profile)` | Highest stream + Natural + JPEG quality 95. |
| `buildShareIntent(uri, mimeType, text)` / `buildShareChooser(...)` | ACTION_SEND for the original file, with `FLAG_GRANT_READ_URI_PERMISSION`. |

Profiles are `ColourProfiles.Profile` (`NATURAL`, `VIVID`, `NATIVE`),
re-exported as the `GxProfile` typealias. Colour science and honest
limits: [../README.md](../README.md#colour-science--gx-natural-colour-honestly).

## Using it

### Option A — copy-in (simplest, what GX6 apps do today)

Copy two files into your app, keeping their packages:

```
app/src/main/java/com/geniusx6/gx6cam/colour/ColourProfiles.kt
sdk/src/main/java/com/geniusx6/gx6cam/sdk/GxCameraLayer.kt
```

### Option B — Gradle module

Add to `settings.gradle.kts`:

```kotlin
include(":sdk")
```

and depend on it: `implementation(project(":sdk"))`.
`sdk/build.gradle.kts` pulls the canonical `ColourProfiles.kt` from
the app source tree (single source of truth — no drifting copies).
If the Lens GX6 app itself adopts `:sdk`, exclude the colour folder
from the app module's sourceSets so the class is not compiled twice:

```kotlin
// app/build.gradle.kts
android {
    sourceSets {
        getByName("main") {
            java.exclude("com/geniusx6/gx6cam/colour/**")
        }
    }
}
```

## Example

```kotlin
import com.geniusx6.gx6cam.sdk.GxCameraLayer
import com.geniusx6.gx6cam.sdk.GxProfile

// Capture config from Camera2's advertised JPEG sizes
val jpegSizes = characteristics
    .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
    ?.getOutputSizes(ImageFormat.JPEG)
val size = jpegSizes?.let { GxCameraLayer.pickHighestStream(it) }

// Colour-grade the captured bitmap (source untouched)
val graded = GxCameraLayer.applyProfile(captured, GxProfile.NATURAL)

// Share the original file
val uri = FileProvider.getUriForFile(context, "${packageName}.fileprovider", file)
startActivity(GxCameraLayer.buildShareChooser(uri))
```

Sharing requires your app to declare a `FileProvider` and a
`file_paths` XML for the folder the photo lives in, and the URI must
be `content://` (a `file://` URI throws on modern Android). Lens GX6's
`GxFileProvider` is a worked example.

## Tests

The SDK and colour pipeline are covered by the pure-JVM suite in
`../tests/` (47 checks, Android types stubbed):

```bash
../tests/run-tests.sh
```

## Honest limits

Same as Lens GX6: this is a colour transform on pixels the phone
already produced, not a new image processor; skin protection is a global
matrix approximation, not face-aware; and no SDK can make other apps
use your camera. Full text in the main README.

Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.

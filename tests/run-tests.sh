#!/usr/bin/env bash
# Lens GX6 — run the pure-JVM colour/SDK/updater tests.
# Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
#
# Uses the workspace toolchains when present; override with
# JAVA_HOME / KOTLINC environment variables on other machines.
set -euo pipefail
cd "$(dirname "$0")/.."

JAVA_HOME="${JAVA_HOME:-$HOME/workspace/.toolchains/jdk-17.0.21.1+2}"
KOTLINC="${KOTLINC:-$HOME/workspace/.toolchains/kotlinc/bin/kotlinc}"
export JAVA_HOME
export PATH="$JAVA_HOME/bin:$PATH"

OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/colour/ColourProfiles.kt \
  sdk/src/main/java/com/geniusx6/gx6cam/sdk/GxCameraLayer.kt \
  tests/stubs/android/graphics/GraphicsStubs.kt \
  tests/stubs/android/content/IntentStub.kt \
  tests/stubs/android/net/UriStub.kt \
  tests/stubs/android/util/SizeStub.kt \
  tests/ColourProfilesTest.kt \
  -include-runtime -d "$OUT/tests.jar"

"$JAVA_HOME/bin/java" -jar "$OUT/tests.jar"

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/camera/LensScanner.kt \
  tests/LensScannerTest.kt \
  -include-runtime -d "$OUT/lens-tests.jar"
"$JAVA_HOME/bin/java" -jar "$OUT/lens-tests.jar"

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/camera/PhotoSizes.kt \
  app/src/main/java/com/geniusx6/gx6cam/camera/UsbWebcam.kt \
  tests/stubs/android/os/BuildStub.kt \
  tests/stubs/android/content/ContextStub.kt \
  tests/stubs/android/content/pm/PackageManagerStub.kt \
  tests/PhotoSizesTest.kt \
  -include-runtime -d "$OUT/photo-tests.jar"
"$JAVA_HOME/bin/java" -jar "$OUT/photo-tests.jar"

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/camera/LensScanner.kt \
  app/src/main/java/com/geniusx6/gx6cam/camera/PhotoSizes.kt \
  app/src/main/java/com/geniusx6/gx6cam/camera/Recommendation.kt \
  tests/RecommendationTest.kt \
  -include-runtime -d "$OUT/rec-tests.jar"
"$JAVA_HOME/bin/java" -jar "$OUT/rec-tests.jar"

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/update/UpdateLogic.kt \
  app/src/main/java/com/geniusx6/gx6cam/update/Changelog.kt \
  tests/UpdateLogicTest.kt \
  -include-runtime -d "$OUT/update-tests.jar"
"$JAVA_HOME/bin/java" -jar "$OUT/update-tests.jar"

"$KOTLINC" \
  app/src/main/java/com/geniusx6/gx6cam/ui/Tips.kt \
  tests/TipsTest.kt \
  -include-runtime -d "$OUT/tips-tests.jar"
"$JAVA_HOME/bin/java" -jar "$OUT/tips-tests.jar"

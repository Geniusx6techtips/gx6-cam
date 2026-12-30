// Lens GX6era Layer SDK — Android library module (optional; see README.md
// "Option A — copy-in" for the zero-build-change route).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.geniusx6.gx6cam.sdk"
    compileSdk = 34

    defaultConfig {
        minSdk = 26 // Android 8.0+, same floor as Lens GX6
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    sourceSets {
        getByName("main") {
            // ColourProfiles.kt is canonical in the app source tree;
            // compile that single file into the SDK instead of keeping
            // a second copy that would drift. If the app module also
            // depends on :sdk, exclude the colour folder there (see
            // sdk/README.md) to avoid a duplicate class.
            java.srcDirs(
                "src/main/java",
                "../app/src/main/java/com/geniusx6/gx6cam/colour",
            )
        }
    }
}

dependencies {
    // Deliberately empty: native Android + Kotlin only.
}

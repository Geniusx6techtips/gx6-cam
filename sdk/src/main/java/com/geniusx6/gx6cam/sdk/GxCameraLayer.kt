// Lens GX6era Layer SDK
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence (see ../LICENSE)
//
// The shared camera layer for GX6 apps: one colour pipeline, one
// capture-size policy, and one share-sheet builder, so Lens GX6,
// GX6 Connect, the GX6 Video Editor and anything after them produce
// photos that look like they came from the same hand. See sdk/README.md.
package com.geniusx6.gx6cam.sdk

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import com.geniusx6.gx6cam.colour.ColourProfiles

/** Colour profiles, re-exported so SDK users need one import. */
typealias GxProfile = ColourProfiles.Profile

/**
 * Entry point for the Lens GX6era Layer.
 *
 * Free and unlimited: no account, no licence check, no network call,
 * no analytics. Everything here runs on-device.
 */
object GxCameraLayer {

    /** SDK version, bumped with the Lens GX6 changelog. */
    const val VERSION = "1.0.0"

    // ------------------------------------------------------------------
    // Profile application
    // ------------------------------------------------------------------

    /**
     * Applies [profile] to [src], returning a new bitmap; [src] is
     * untouched. Delegates to [ColourProfiles.applyToBitmap] — see its
     * doc for the pipeline (matrix + tone-curve LUT, no sharpening).
     */
    fun applyProfile(src: Bitmap, profile: GxProfile): Bitmap =
        ColourProfiles.applyToBitmap(src, profile)

    /** Pure-pixel variant (packed ARGB), for tests and non-Bitmap code. */
    fun applyProfileToPixels(pixels: IntArray, profile: GxProfile): IntArray =
        ColourProfiles.applyToPixels(pixels, profile)

    /** Next profile in UI cycle order: Natural -> Vivid -> Native -> … */
    fun nextProfile(profile: GxProfile): GxProfile = when (profile) {
        GxProfile.NATURAL -> GxProfile.VIVID
        GxProfile.VIVID -> GxProfile.NATIVE
        GxProfile.NATIVE -> GxProfile.NATURAL
    }

    /** Parses a persisted profile name; unknown values fall back to Natural. */
    fun profileFromName(name: String?): GxProfile =
        ColourProfiles.Profile.values()
            .firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: GxProfile.NATURAL

    /** Plain-English label for UI. */
    fun profileLabel(profile: GxProfile): String = when (profile) {
        GxProfile.NATURAL -> "Natural"
        GxProfile.VIVID -> "Vivid"
        GxProfile.NATIVE -> "Native"
    }

    // ------------------------------------------------------------------
    // Capture configuration: pick the highest stream
    // ------------------------------------------------------------------

    /** A capture/preview stream size, SDK-owned so policy is JVM-testable. */
    data class CaptureSize(val width: Int, val height: Int) {
        init {
            require(width > 0 && height > 0) { "CaptureSize must be positive: ${width}x$height" }
        }

        val pixels: Long get() = width.toLong() * height.toLong()
        val aspectRatio: Double get() = width.toDouble() / height.toDouble()

        /** Bytes for one ARGB_8888 bitmap of this size. */
        val argbBytes: Long get() = pixels * 4L

        override fun toString(): String = "${width}x$height"
    }

    /**
     * Everything a GX6 app needs to take one photo the GX6 way.
     *
     * [jpegQuality] defaults to 95: high enough that JPEG artefacts do
     * not undo the colour work, without the file-size jump of 100
     * (which still is not lossless — say so in UI if you offer it).
     */
    data class CaptureConfig(
        val size: CaptureSize?,
        val profile: GxProfile = GxProfile.NATURAL,
        val jpegQuality: Int = 95,
    ) {
        init {
            require(jpegQuality in 1..100) { "jpegQuality must be 1..100: $jpegQuality" }
        }
    }

    /**
     * Picks the highest-resolution stream from [sizes] — the GX6
     * policy is "capture at the sensor's best, downscale later",
     * because a smaller capture can never be un-shrunk.
     *
     * Tie-breaking, in order: most pixels; then aspect ratio closest
     * to [targetAspectRatio] if given (e.g. 4.0/3.0 for stills,
     * 16.0/9.0 for video); then the wider frame.
     *
     * [maxPixels] caps the choice for memory-constrained paths
     * (preview, thumbnails): the highest size at or under the cap
     * wins; if every size is over the cap, the smallest one is
     * returned rather than failing. Returns null only for an empty
     * list — callers should then let the camera stack choose.
     */
    fun pickHighestStream(
        sizes: List<CaptureSize>,
        maxPixels: Long? = null,
        targetAspectRatio: Double? = null,
    ): CaptureSize? {
        if (sizes.isEmpty()) return null
        val eligible = if (maxPixels == null) {
            sizes
        } else {
            sizes.filter { it.pixels <= maxPixels }.ifEmpty {
                return sizes.minWith(compareBy<CaptureSize> { it.pixels }.thenBy { it.width })
            }
        }
        return eligible.maxWith(
            compareBy<CaptureSize> { it.pixels }
                .thenBy { size ->
                    // Negated so "max" picks the closest aspect ratio.
                    if (targetAspectRatio == null) 0.0
                    else -kotlin.math.abs(size.aspectRatio - targetAspectRatio)
                }
                .thenBy { it.width },
        )
    }

    /** [pickHighestStream] for Camera2's [Size] arrays. */
    fun pickHighestStream(
        sizes: Array<Size>,
        maxPixels: Long? = null,
        targetAspectRatio: Double? = null,
    ): Size? {
        val picked = pickHighestStream(
            sizes.map { CaptureSize(it.width, it.height) },
            maxPixels,
            targetAspectRatio,
        ) ?: return null
        return sizes.first { it.width == picked.width && it.height == picked.height }
    }

    /**
     * Recommended still-capture config for a camera advertising
     * [sizes] (e.g. from
     * `StreamConfigurationMap.getOutputSizes(ImageFormat.JPEG)`):
     * highest stream, Natural profile, JPEG quality 95.
     */
    fun recommendedCaptureConfig(
        sizes: List<CaptureSize>,
        profile: GxProfile = GxProfile.NATURAL,
        maxPixels: Long? = null,
    ): CaptureConfig = CaptureConfig(
        size = pickHighestStream(sizes, maxPixels, targetAspectRatio = 4.0 / 3.0),
        profile = profile,
        jpegQuality = 95,
    )

    // ------------------------------------------------------------------
    // Sharing
    // ------------------------------------------------------------------

    /**
     * Builds an ACTION_SEND intent for one photo.
     *
     * [uri] should be a `content://` URI from your app's FileProvider
     * (a `file://` URI throws FileUriExposedException on modern
     * Android and grants the receiver nothing). The read-permission
     * flag is set here; the caller must still declare the provider
     * and a `file_paths` XML — see sdk/README.md.
     */
    fun buildShareIntent(
        uri: Uri,
        mimeType: String = "image/jpeg",
        text: String? = null,
    ): Intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        if (text != null) putExtra(Intent.EXTRA_TEXT, text)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** [buildShareIntent] wrapped in the system share-sheet chooser. */
    fun buildShareChooser(
        uri: Uri,
        mimeType: String = "image/jpeg",
        text: String? = null,
        title: String = "Share photo",
    ): Intent = Intent.createChooser(buildShareIntent(uri, mimeType, text), title)
}

// Lens GX6 — device-scan recommendation (pure, unit-tested).
// The phone is scanned (model, cameras/lenses, megapixel options) and
// Lens GX6 recommends a balanced everyday setup: best main lens at 1x,
// Natural colour, and a megapixel size that balances detail with speed
// and file size (e.g. 24M balanced when the phone offers it, with the
// 200M maximum still one tap away for max detail).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.camera

import kotlin.math.abs

/** What Lens GX6 recommends for this phone, from the real scan. */
data class DeviceRecommendation(
    val model: String,
    val lensCount: Int,
    val lensLabel: String,              // recommended lens pill, e.g. "1"
    val lensRatio: Float,               // 1f = best main lens
    val mpOption: PhotoSizeOption?,     // recommended (balanced) size
    val maxMpOption: PhotoSizeOption?,  // largest size = max detail
    val profileName: String = "Natural",
    val headline: String,
    val detail: String
) {
    /** "24M balanced · 1x main lens · Natural" */
    val summary: String
        get() = listOfNotNull(
            mpOption?.let { "${it.topLabel} balanced" },
            "${lensLabel}x main lens",
            profileName
        ).joinToString(" · ")
}

object Recommendation {

    /**
     * Balanced megapixels: prefer a real ~24 MP size when the phone
     * offers one (detail without 200 MP file sizes / slow processing);
     * else a ~12 MP size when the sensor is much bigger; else simply
     * the largest size the phone has. Only real scanned sizes are
     * ever recommended — nothing is invented.
     */
    fun balancedMp(options: List<PhotoSizeOption>): PhotoSizeOption? {
        if (options.isEmpty()) return null
        val sorted = options.sortedByDescending { it.pixels }
        val maxMp = sorted.first().megapixels
        // ~24M sweet spot (18–32 MP), closest to 24.
        sorted.filter { it.megapixels in 18f..32f }
            .minByOrNull { abs(it.megapixels - 24f) }
            ?.let { return it }
        // Big sensor but no 24M step: ~12M everyday size.
        if (maxMp > 20f) {
            sorted.filter { it.megapixels in 9f..16f }
                .minByOrNull { abs(it.megapixels - 12f) }
                ?.let { return it }
        }
        return sorted.first()
    }

    fun recommend(
        model: String,
        lensOptions: List<LensOption>,
        photoOptions: List<PhotoSizeOption>
    ): DeviceRecommendation {
        val main = lensOptions.firstOrNull { it.isMain }
            ?: lensOptions.minByOrNull { abs(it.ratio - 1f) }
        val balanced = balancedMp(photoOptions)
        val max = photoOptions.maxByOrNull { it.pixels }
        val lensCount = lensOptions.size
        val mpList = photoOptions.sortedByDescending { it.pixels }
            .joinToString(" / ") { it.topLabel }
        val headline = "Recommended for $model"
        val detail = buildString {
            append("Scanned $lensCount lens${if (lensCount == 1) "" else "es"}")
            if (mpList.isNotEmpty()) append(" · photo sizes $mpList")
            append(". ")
            if (balanced != null && max != null && balanced.pixels < max.pixels) {
                append("${balanced.topLabel} balanced for everyday shots — " +
                    "fast, smaller files, full quality. " +
                    "Tap ${max.topLabel} at the top any time for max detail. ")
            } else if (balanced != null) {
                append("${balanced.topLabel} is this phone's best photo size. ")
            }
            append("Best main lens at 1x, Natural colour for true-to-life skin tones.")
        }
        return DeviceRecommendation(
            model = model,
            lensCount = lensCount,
            lensLabel = main?.label ?: "1",
            lensRatio = main?.ratio ?: 1f,
            mpOption = balanced,
            maxMpOption = max,
            profileName = "Natural",
            headline = headline,
            detail = detail
        )
    }
}

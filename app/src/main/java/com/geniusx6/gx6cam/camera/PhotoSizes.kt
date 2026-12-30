// Lens GX6 — megapixel / aspect selector logic (pure, unit-tested).
// The phone is scanned for the JPEG sizes it actually supports
// (including ultra-high-resolution sensor sizes where Android exposes
// them, e.g. 200 MP on Galaxy Ultra-class phones). Options shown are
// real sizes only — never invented megapixel numbers.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.camera

import java.util.Locale
import kotlin.math.abs

/** One selectable photo size the phone really supports. */
data class PhotoSizeOption(
    val width: Int,
    val height: Int,
    val highRes: Boolean = false   // needs SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION
) {
    val pixels: Long get() = width.toLong() * height
    val megapixels: Float get() = pixels / 1_000_000f
    val aspect: Float get() = if (height == 0) 0f else width.toFloat() / height

    /** "200 MP", "50 MP", "12.5 MP" — whole numbers stay whole. */
    val mpLabel: String
        get() {
            val mp = megapixels
            return if (abs(mp - Math.round(mp)) < 0.06f || (mp >= 20f && abs(mp - Math.round(mp)) < 0.5f)) "${Math.round(mp)} MP"
            else String.format(Locale.US, "%.1f MP", mp)
        }

    /** Compact top-bar label like Samsung's: "200M", "50M", "24M", "12M".
     *  Nominal sensor classes: 199.8 MP reads 200M, 12.5 MP reads 12M. */
    val topLabel: String
        get() {
            val mp = megapixels
            val whole = mp.toInt()
            val shown = if (mp - whole >= 0.75f) whole + 1 else whole
            return "${shown.coerceAtLeast(1)}M"
        }

    val label: String get() = "$mpLabel · $width×$height"
    val aspectLabel: String get() = PhotoSizes.aspectLabel(aspect)
}

object PhotoSizes {

    /** Aspect choices offered in Settings. FULL = the sensor's native shape. */
    enum class Aspect(val title: String, val ratio: Float) {
        FULL("Full", 0f), R43("4:3", 4f / 3f), R169("16:9", 16f / 9f), R11("1:1", 1f)
    }

    fun aspectLabel(aspect: Float): String = when {
        aspect <= 0f -> "—"
        abs(aspect - 4f / 3f) < 0.04f -> "4:3"
        abs(aspect - 16f / 9f) < 0.04f -> "16:9"
        abs(aspect - 1f) < 0.04f -> "1:1"
        abs(aspect - 3f / 2f) < 0.04f -> "3:2"
        else -> String.format(Locale.US, "%.2f:1", aspect)
    }

    /**
     * Build the megapixel options for one aspect choice.
     *
     * From every supported size (normal + high-res), keep those matching
     * the aspect (FULL keeps the sensor's native aspect = aspect of the
     * largest size), then pick a clean ladder: the maximum, then each
     * next size at most ~62% of the previous pixel count, so a phone
     * offering 200/50/12 MP shows exactly that instead of 40 near-dupes.
     * At most [maxOptions] entries, largest first. Default = first
     * (best quality).
     */
    fun options(
        normalSizes: List<Pair<Int, Int>>,
        highResSizes: List<Pair<Int, Int>> = emptyList(),
        aspect: Aspect = Aspect.FULL,
        maxOptions: Int = 5
    ): List<PhotoSizeOption> {
        val all = (normalSizes.map { PhotoSizeOption(it.first, it.second, false) } +
            highResSizes.map { PhotoSizeOption(it.first, it.second, true) })
            .filter { it.width > 0 && it.height > 0 && it.pixels >= 900_000L }
            // Same dimensions from both lists: keep the normal one.
            .groupBy { it.width to it.height }
            .map { (_, group) -> group.minByOrNull { it.highRes }!! }
            .sortedByDescending { it.pixels }
        if (all.isEmpty()) return emptyList()

        val wantedRatio = if (aspect == Aspect.FULL) all.first().aspect else aspect.ratio
        var pool = all.filter { abs(it.aspect - wantedRatio) < 0.035f }
        if (pool.isEmpty()) pool = all   // phone has nothing at that aspect

        val ladder = mutableListOf<PhotoSizeOption>()
        for (option in pool) {
            val last = ladder.lastOrNull()
            if (last == null || option.pixels <= last.pixels * 0.62) {
                ladder += option
                if (ladder.size >= maxOptions) break
            }
        }
        // Always offer the smallest sensible size too if the ladder is
        // short and the pool goes much lower (fast-share size).
        val smallest = pool.last()
        if (ladder.size < maxOptions && smallest.pixels < (ladder.lastOrNull()?.pixels ?: 0L) * 0.62 &&
            ladder.none { it.width == smallest.width && it.height == smallest.height }
        ) ladder += smallest
        return ladder
    }

    /** Which aspects actually have sizes on this phone (FULL always). */
    fun availableAspects(
        normalSizes: List<Pair<Int, Int>>,
        highResSizes: List<Pair<Int, Int>> = emptyList()
    ): List<Aspect> {
        val all = normalSizes + highResSizes
        if (all.isEmpty()) return listOf(Aspect.FULL)
        val nativeAspect = all.maxByOrNull { it.first.toLong() * it.second }
            ?.let { it.first.toFloat() / it.second } ?: (4f / 3f)
        val out = mutableListOf(Aspect.FULL)
        for (a in listOf(Aspect.R43, Aspect.R169, Aspect.R11)) {
            if (abs(a.ratio - nativeAspect) < 0.035f) continue  // same as Full
            if (all.any { abs(it.first.toFloat() / it.second - a.ratio) < 0.035f }) out += a
        }
        return out
    }

    /**
     * Resolve the saved choice against what this lens supports now:
     * exact match wins, else the closest megapixel count, else the
     * default (largest = best quality).
     */
    fun resolve(
        options: List<PhotoSizeOption>,
        savedWidth: Int,
        savedHeight: Int
    ): PhotoSizeOption? {
        if (options.isEmpty()) return null
        options.firstOrNull { it.width == savedWidth && it.height == savedHeight }
            ?.let { return it }
        if (savedWidth <= 0 || savedHeight <= 0) return options.first()
        val savedPixels = savedWidth.toLong() * savedHeight
        return options.minByOrNull { abs(it.pixels - savedPixels) } ?: options.first()
    }
}

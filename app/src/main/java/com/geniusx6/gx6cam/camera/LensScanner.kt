// GX6 Cam — lens scanning / selection logic (pure, unit-tested).
// The phone is scanned for every real physical lens; the best main lens
// becomes the default 1x, ultra-wide/tele lenses become tappable pills
// (.6 / 2 / 3 / 5 …) mapped to the actual hardware, never fake labels.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.camera

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/** One camera the phone exposes (logical multi-camera or physical lens). */
data class LensCandidate(
    val cameraId: String,
    val parentId: String? = null,       // logical camera this physical lens belongs to
    val isFront: Boolean = false,
    val isLogical: Boolean = false,
    val focalMm: Float = 0f,            // real focal length
    val equivMm: Float = 0f,            // 35mm-equivalent focal length
    val sensorAreaMm2: Float = 0f,
    val jpegMp: Float = 0f,
    val hasOis: Boolean = false,
    val hardwareLevel: Int = 0          // Camera2 INFO_SUPPORTED_HARDWARE_LEVEL_*
)

/** A tappable lens pill in the viewfinder. */
data class LensOption(
    val cameraId: String,
    val label: String,                  // ".6", "1", "2", "3", "5" …
    val ratio: Float,                   // vs the main lens (1.0 = main)
    val equivMm: Float,
    val isMain: Boolean,
    val isLogical: Boolean,
    val candidate: LensCandidate
)

object LensScanner {

    /** 35mm-equivalent focal length from real focal + physical sensor size. */
    fun equivFocalMm(focalMm: Float, sensorWidthMm: Float, sensorHeightMm: Float): Float {
        if (focalMm <= 0f || sensorWidthMm <= 0f || sensorHeightMm <= 0f) return 0f
        val diag = sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm)
        if (diag <= 0f) return 0f
        return focalMm * 43.27f / diag   // full-frame diagonal ≈ 43.27mm
    }

    /**
     * Score for "best main lens": big sensor + many megapixels + OIS +
     * a classic ~24mm-equivalent field of view wins. Ultra-wide and tele
     * lenses are penalised by focal distance from 24mm, tiny depth/macro
     * sensors by area/MP.
     */
    fun mainScore(c: LensCandidate): Float {
        if (c.isFront) return -1000f
        var score = 0f
        score += ln((c.sensorAreaMm2 + 1f).toDouble()).toFloat() * 18f
        score += ln((c.jpegMp + 1f).toDouble()).toFloat() * 10f
        if (c.hasOis) score += 8f
        score += c.hardwareLevel.coerceIn(0, 3) * 2f
        val equiv = if (c.equivMm > 0f) c.equivMm else 24f
        // log-distance from 24mm: .6x ultra (13mm) and 5x tele (120mm)
        // both lose heavily; a 23–28mm main barely loses anything.
        score -= abs(ln((equiv / 24f).toDouble())).toFloat() * 42f
        if (c.jpegMp in 0.1f..3.9f) score -= 25f          // depth/macro toy sensors
        if (c.sensorAreaMm2 in 0.1f..7f) score -= 12f
        return score
    }

    /** The best main (1x) candidate among back cameras, or null. */
    fun bestMain(candidates: List<LensCandidate>): LensCandidate? =
        candidates.filter { !it.isFront }.maxByOrNull { mainScore(it) }

    /** Pill label for a ratio: 0.6 -> ".6", 1.0 -> "1", 2.94 -> "3", 4.6 -> "4.6". */
    fun ratioLabel(ratio: Float): String {
        if (ratio <= 0f) return "1"
        val rounded = Math.round(ratio * 10f) / 10f
        return when {
            abs(ratio - Math.round(ratio)) < 0.18f -> "${Math.round(ratio)}"
            rounded < 1f -> String.format(Locale.US, "%.1f", rounded).removePrefix("0")
            else -> String.format(Locale.US, "%.1f", rounded)
        }
    }

    /**
     * Build the lens pills for one facing.
     *
     * Back: every distinct real lens, sorted wide→tele. The 1x pill maps
     * to the logical multi-camera when the phone offers one (best fusion /
     * processing for the main shot), other pills map to their physical
     * lens. Near-duplicate ratios (logical + its own physical main, a
     * 2x crop camera, …) collapse to one pill.
     * Front: a single 1x pill (front physical extras are rarely usable).
     */
    fun buildOptions(candidates: List<LensCandidate>, front: Boolean): List<LensOption> {
        val pool = candidates.filter { it.isFront == front }
        if (pool.isEmpty()) return emptyList()
        if (front) {
            val best = pool.maxByOrNull { it.jpegMp } ?: return emptyList()
            return listOf(LensOption(best.cameraId, "1", 1f, best.equivMm, true, best.isLogical, best))
        }
        val main = bestMain(pool) ?: return emptyList()
        val mainEquiv = if (main.equivMm > 0f) main.equivMm else 24f

        // Prefer, per ratio bucket: logical for main, physical elsewhere,
        // then bigger sensor / more MP.
        fun preference(c: LensCandidate, ratio: Float): Float {
            var p = mainScore(c)
            if (abs(ratio - 1f) < 0.18f && c.isLogical) p += 30f
            if (abs(ratio - 1f) >= 0.18f && !c.isLogical) p += 30f
            return p
        }

        val withRatio = pool.map { c ->
            val equiv = if (c.equivMm > 0f) c.equivMm else mainEquiv
            c to (equiv / mainEquiv)
        }.filter { (_, ratio) -> ratio in 0.35f..12f }

        val chosen = mutableListOf<Pair<LensCandidate, Float>>()
        for ((cand, ratio) in withRatio.sortedByDescending { (c, r) -> preference(c, r) }) {
            val duplicate = chosen.any { (_, r) -> abs(ln((ratio / r).toDouble())) < 0.14 }
            if (!duplicate) chosen += cand to ratio
        }
        // Always keep the main pill even if scoring oddities dropped it.
        if (chosen.none { abs(it.second - 1f) < 0.18f }) chosen += main to 1f

        return chosen.sortedBy { it.second }.map { (cand, ratio) ->
            val isMain = abs(ratio - 1f) < 0.18f
            LensOption(
                cameraId = cand.cameraId,
                label = if (isMain) "1" else ratioLabel(ratio),
                ratio = ratio,
                equivMm = if (cand.equivMm > 0f) cand.equivMm else mainEquiv * ratio,
                isMain = isMain,
                isLogical = cand.isLogical,
                candidate = cand
            )
        }
    }
}

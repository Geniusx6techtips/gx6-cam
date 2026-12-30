// Lens GX6 — lens scanning / selection logic (pure, unit-tested).
// The phone is scanned for every real physical lens; the best main lens
// becomes the default 1x, ultra-wide/tele lenses become tappable pills
// (.6 / 1x / 2 / 3 / 5 / 10) mapped to the actual hardware.
//
// Samsung lesson (S26, v1.2 bug): physical lens IDs behind a logical
// multi-camera are often NOT in CameraManager.cameraIdList and cannot be
// opened directly — openCamera("6") throws CAMERA_DISCONNECTED. So a
// pill only opens its own cameraId when that ID is really openable;
// otherwise it opens the logical main camera and reaches the lens via
// CONTROL_ZOOM_RATIO (the HAL switches physical lenses itself), with a
// crop-region fallback for zoom > 1 where zoom ratio is unavailable.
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
    val hardwareLevel: Int = 0,         // Camera2 INFO_SUPPORTED_HARDWARE_LEVEL_*
    /** True only when this ID is in CameraManager.cameraIdList and may be
     *  passed to openCamera(). Physical lenses behind a logical camera
     *  are usually NOT openable (Samsung) — never open them directly. */
    val openable: Boolean = true,
    /** CONTROL_ZOOM_RATIO_RANGE of this camera (logical multi-cameras
     *  report e.g. 0.6..10+); 1..maxDigitalZoom when unavailable. */
    val zoomRatioMin: Float = 1f,
    val zoomRatioMax: Float = 1f
)

/** A tappable lens pill in the viewfinder. */
data class LensOption(
    val cameraId: String,               // unique pill key (physical id, or host@ratio for zoom stops)
    val label: String,                  // ".6", "1", "2", "3", "5", "10" …
    val ratio: Float,                   // vs the main lens (1.0 = main)
    val equivMm: Float,
    val isMain: Boolean,
    val isLogical: Boolean,
    val candidate: LensCandidate,
    /** The ONLY id that may be passed to openCamera() for this pill:
     *  the lens itself when openable, else the logical main camera. */
    val openCameraId: String = cameraId,
    /** CONTROL_ZOOM_RATIO to apply on [openCameraId] (1 = none). For a
     *  non-openable physical lens this is its ratio vs main; the HAL
     *  switches to that physical lens itself. */
    val zoomRatio: Float = 1f
) {
    /** True when this pill is reached by zooming the logical camera
     *  rather than opening a separate camera device. */
    val viaZoom: Boolean get() = openCameraId != candidate.cameraId || zoomRatio != 1f
}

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

        // The logical multi-camera that hosts the physical lenses: the
        // only safe device to open for non-openable physical IDs.
        val host = pool.filter { it.isLogical && it.openable }
            .minByOrNull { abs(ln(((if (it.equivMm > 0f) it.equivMm else mainEquiv) / mainEquiv).toDouble())) }
            ?: pool.firstOrNull { it.openable && abs((if (it.equivMm > 0f) it.equivMm else mainEquiv) / mainEquiv - 1f) < 0.18f }

        fun optionFor(cand: LensCandidate, ratio: Float): LensOption {
            val isMain = abs(ratio - 1f) < 0.18f
            val equiv = if (cand.equivMm > 0f) cand.equivMm else mainEquiv * ratio
            return when {
                // Main pill: always the logical host when there is one
                // (best fusion/processing), zoom ratio 1.
                isMain && host != null -> LensOption(
                    cameraId = cand.cameraId, label = "1", ratio = ratio,
                    equivMm = equiv, isMain = true, isLogical = true,
                    candidate = cand, openCameraId = host.cameraId, zoomRatio = 1f)
                // Directly openable lens (its ID is in cameraIdList).
                cand.openable -> LensOption(
                    cameraId = cand.cameraId,
                    label = if (isMain) "1" else ratioLabel(ratio), ratio = ratio,
                    equivMm = equiv, isMain = isMain, isLogical = cand.isLogical,
                    candidate = cand, openCameraId = cand.cameraId, zoomRatio = 1f)
                // Samsung-style hidden physical lens: NEVER open its ID.
                // Open the logical main and zoom to its ratio instead.
                host != null -> LensOption(
                    cameraId = cand.cameraId,
                    label = if (isMain) "1" else ratioLabel(ratio), ratio = ratio,
                    equivMm = equiv, isMain = isMain, isLogical = false,
                    candidate = cand, openCameraId = host.cameraId, zoomRatio = ratio)
                else -> LensOption(
                    cameraId = cand.cameraId,
                    label = if (isMain) "1" else ratioLabel(ratio), ratio = ratio,
                    equivMm = equiv, isMain = isMain, isLogical = cand.isLogical,
                    candidate = cand, openCameraId = cand.cameraId, zoomRatio = 1f)
            }
        }

        val options = chosen.map { (cand, ratio) -> optionFor(cand, ratio) }
            .toMutableList()

        // Clean Samsung-style zoom stops on the logical camera: fill in
        // 2x / 10x (crop-zoom stops between/after the real lenses) when
        // the logical camera's zoom range really covers them. Only
        // stops the HAL reports are added — never invented reach.
        if (host != null && host.isLogical) {
            val zMin = if (host.zoomRatioMin > 0f) host.zoomRatioMin else 1f
            val zMax = if (host.zoomRatioMax > 0f) host.zoomRatioMax else 1f
            for (stop in listOf(2f, 10f)) {
                val covered = stop in zMin..zMax
                val already = options.any { abs(ln((it.ratio / stop).toDouble())) < 0.14 }
                val beyondRealTele = stop == 10f &&
                    options.none { it.ratio >= 4f }
                if (covered && !already && !beyondRealTele) {
                    options += LensOption(
                        cameraId = "${host.cameraId}@${ratioLabel(stop)}",
                        label = ratioLabel(stop), ratio = stop,
                        equivMm = mainEquiv * stop, isMain = false,
                        isLogical = true, candidate = host,
                        openCameraId = host.cameraId, zoomRatio = stop)
                }
            }
        }
        return options.sortedBy { it.ratio }
    }

    /**
     * Clamp a wanted zoom ratio to what the opened camera reports.
     * Returns the ratio to put in CONTROL_ZOOM_RATIO.
     */
    fun clampZoomRatio(wanted: Float, rangeMin: Float, rangeMax: Float): Float {
        val lo = if (rangeMin > 0f) rangeMin else 1f
        val hi = if (rangeMax >= lo) rangeMax else lo
        return wanted.coerceIn(lo, hi)
    }
}

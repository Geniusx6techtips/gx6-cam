// Lens GX6 — device-scan recommendation tests (pure JVM).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package com.geniusx6.gx6cam.tests

import com.geniusx6.gx6cam.camera.LensCandidate
import com.geniusx6.gx6cam.camera.LensScanner
import com.geniusx6.gx6cam.camera.PhotoSizes
import com.geniusx6.gx6cam.camera.Recommendation

private var checks = 0
private fun check(cond: Boolean, msg: String) {
    checks++
    if (!cond) throw AssertionError("FAIL: $msg")
}

fun main() {
    // S26 Ultra-style scan: 200/50/24/12M sizes, .6/1/2/3/5/10 lenses.
    val sizes = PhotoSizes.options(
        listOf(8160 to 6120, 5712 to 4284, 4000 to 3000),
        listOf(16320 to 12240))
    check(sizes.map { it.topLabel } == listOf("200M", "50M", "24M", "12M"),
        "scan sizes ${sizes.map { it.topLabel }}")
    check(Recommendation.balancedMp(sizes)?.topLabel == "24M",
        "24M balanced recommended")

    val logical = LensCandidate("0", isLogical = true, equivMm = 24f,
        sensorAreaMm2 = 71f, jpegMp = 200f, hasOis = true, hardwareLevel = 3,
        zoomRatioMin = 0.6f, zoomRatioMax = 100f)
    val tele = LensCandidate("6", parentId = "0", equivMm = 69f,
        sensorAreaMm2 = 20f, jpegMp = 10f, hasOis = true, hardwareLevel = 3,
        openable = false)
    val lenses = LensScanner.buildOptions(listOf(logical, tele), front = false)

    val rec = Recommendation.recommend("Samsung Galaxy S26 Ultra", lenses, sizes)
    check(rec.headline.contains("Galaxy S26 Ultra"), "headline has model")
    check(rec.mpOption?.topLabel == "24M", "rec MP 24M")
    check(rec.maxMpOption?.topLabel == "200M", "max detail 200M kept")
    check(rec.lensLabel == "1" && rec.lensRatio == 1f, "rec main lens 1x")
    check(rec.profileName == "Natural", "rec Natural profile")
    check(rec.summary.contains("24M balanced"), "summary ${rec.summary}")
    check(rec.detail.contains("200M"), "detail mentions max detail tap")
    check(rec.lensCount == lenses.size, "lens count from scan")

    // No 24M step on a big sensor: fall back to ~12M balanced.
    val no24 = PhotoSizes.options(
        listOf(8160 to 6120, 4000 to 3000), listOf(16320 to 12240))
    check(Recommendation.balancedMp(no24)?.topLabel == "12M",
        "12M balanced fallback got ${Recommendation.balancedMp(no24)?.topLabel}")

    // Small-sensor phone: recommend its real maximum, invent nothing.
    val small = PhotoSizes.options(listOf(4000 to 3000, 3264 to 2448), emptyList())
    check(Recommendation.balancedMp(small)?.topLabel == "12M", "small phone max")
    check(Recommendation.balancedMp(emptyList()) == null, "empty scan safe")

    val bare = Recommendation.recommend("Pixel", emptyList(), emptyList())
    check(bare.mpOption == null && bare.lensLabel == "1", "bare rec safe")

    println("RecommendationTest: $checks checks passed")
}

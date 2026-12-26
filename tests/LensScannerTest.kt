// GX6 Cam — lens scanner tests (pure JVM).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package com.geniusx6.gx6cam.tests

import com.geniusx6.gx6cam.camera.LensCandidate
import com.geniusx6.gx6cam.camera.LensScanner
import kotlin.math.abs

private var checks = 0
private fun check(cond: Boolean, msg: String) {
    checks++
    if (!cond) throw AssertionError("FAIL: $msg")
}
private fun near(a: Float, b: Float, tol: Float = 0.6f) = abs(a - b) <= tol

fun main() {
    // Equiv focal: 6.3mm on a 9.8x7.3mm sensor ≈ 24mm equivalent.
    check(near(LensScanner.equivFocalMm(6.3f, 9.8f, 7.3f), 22.3f, 1.0f), "equiv focal main")
    check(LensScanner.equivFocalMm(0f, 9f, 7f) == 0f, "equiv zero guard")

    // Ratio labels like the pills: .6 / 1 / 2 / 3 / 5
    check(LensScanner.ratioLabel(0.55f) == ".6", "label .6 got ${LensScanner.ratioLabel(0.55f)}")
    check(LensScanner.ratioLabel(1f) == "1", "label 1")
    check(LensScanner.ratioLabel(2.94f) == "3", "label 3")
    check(LensScanner.ratioLabel(5.04f) == "5", "label 5")
    check(LensScanner.ratioLabel(4.6f) == "4.6", "label 4.6")

    // Galaxy-style quad: logical main + ultra .6 + main physical + 3x + 5x + depth toy
    val logical = LensCandidate("0", isLogical = true, focalMm = 6.3f, equivMm = 24f,
        sensorAreaMm2 = 71f, jpegMp = 200f, hasOis = true, hardwareLevel = 3)
    val ultra = LensCandidate("2", parentId = "0", focalMm = 2.2f, equivMm = 14f,
        sensorAreaMm2 = 30f, jpegMp = 50f, hardwareLevel = 3)
    val mainPhys = LensCandidate("3", parentId = "0", focalMm = 6.3f, equivMm = 24f,
        sensorAreaMm2 = 71f, jpegMp = 200f, hasOis = true, hardwareLevel = 3)
    val tele3 = LensCandidate("4", parentId = "0", focalMm = 7.9f, equivMm = 69f,
        sensorAreaMm2 = 20f, jpegMp = 10f, hasOis = true, hardwareLevel = 3)
    val tele5 = LensCandidate("5", parentId = "0", focalMm = 18.6f, equivMm = 120f,
        sensorAreaMm2 = 28f, jpegMp = 50f, hasOis = true, hardwareLevel = 3)
    val depth = LensCandidate("6", parentId = "0", focalMm = 1.8f, equivMm = 22f,
        sensorAreaMm2 = 4f, jpegMp = 2f, hardwareLevel = 2)
    val front = LensCandidate("1", isFront = true, focalMm = 3.0f, equivMm = 26f,
        sensorAreaMm2 = 18f, jpegMp = 12f, hardwareLevel = 3)
    val all = listOf(logical, ultra, mainPhys, tele3, tele5, depth, front)

    val best = LensScanner.bestMain(all)
    check(best != null && near(best.equivMm, 24f), "best main is 24mm, got $best")
    check(best!!.cameraId == "0" || best.cameraId == "3", "best main id logical/physical")

    val options = LensScanner.buildOptions(all, front = false)
    val labels = options.map { it.label }
    check(labels == listOf(".6", "1", "3", "5"), "pills .6/1/3/5 got $labels")
    check(options.first { it.isMain }.cameraId == "0", "1x maps to logical main")
    check(options.first { it.label == ".6" }.cameraId == "2", ".6 maps to ultra physical")
    check(options.first { it.label == "5" }.cameraId == "5", "5 maps to tele physical")
    check(options.none { it.cameraId == "6" }, "depth toy excluded/deduped")

    // Single-camera phone: one 1x pill only.
    val single = LensScanner.buildOptions(listOf(mainPhys), front = false)
    check(single.size == 1 && single[0].label == "1" && single[0].isMain, "single lens")

    // Front: single 1x.
    val frontOpts = LensScanner.buildOptions(all, front = true)
    check(frontOpts.size == 1 && frontOpts[0].cameraId == "1", "front single")

    // No equiv data (old phone): still returns a main pill, no crash.
    val bare = LensCandidate("0", jpegMp = 12f)
    val bareOpts = LensScanner.buildOptions(listOf(bare), front = false)
    check(bareOpts.size == 1 && bareOpts[0].isMain, "bare candidate main")

    println("LensScannerTest: $checks checks passed")
}

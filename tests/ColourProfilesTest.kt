// Lens GX6 — pure-JVM tests for ColourProfiles + GxCameraLayer
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
//
// No JUnit, no Android runtime: run with ./tests/run-tests.sh
// (kotlinc + JDK 17). The android.* types come from tests/stubs/,
// whose Canvas really applies the colour matrix, so applyToBitmap
// is exercised end to end. Pixel tests stay pure (applyToPixels).
package com.geniusx6.gx6cam.tests

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import com.geniusx6.gx6cam.colour.ColourProfiles
import com.geniusx6.gx6cam.colour.ColourProfiles.Profile
import com.geniusx6.gx6cam.sdk.GxCameraLayer
import kotlin.math.abs
import kotlin.system.exitProcess

private var passed = 0
private var failed = 0

private fun check(name: String, condition: Boolean, detail: String = "") {
    if (condition) {
        passed++
        println("  PASS  $name")
    } else {
        failed++
        println("  FAIL  $name  $detail")
    }
}

private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
    (a shl 24) or (r shl 16) or (g shl 8) or b

private fun rOf(px: Int) = (px shr 16) and 0xFF
private fun gOf(px: Int) = (px shr 8) and 0xFF
private fun bOf(px: Int) = px and 0xFF
private fun aOf(px: Int) = (px ushr 24) and 0xFF
private fun saturation(px: Int): Int =
    maxOf(rOf(px), gOf(px), bOf(px)) - minOf(rOf(px), gOf(px), bOf(px))

private fun one(px: Int, profile: Profile): Int =
    ColourProfiles.applyToPixels(intArrayOf(px), profile)[0]

private fun describe(px: Int) = "(${rOf(px)},${gOf(px)},${bOf(px)}) a=${aOf(px)}"

fun main() {
    println("ColourProfiles / GxCameraLayer tests")

    // ---- Native is identity -------------------------------------------
    val samples = intArrayOf(
        argb(255, 0, 0, 0), argb(255, 255, 255, 255),
        argb(128, 198, 134, 105), argb(0, 10, 200, 90),
    )
    check(
        "NATIVE pixels unchanged (incl. alpha)",
        ColourProfiles.applyToPixels(samples, Profile.NATIVE).contentEquals(samples),
    )
    check(
        "NATIVE matrix is identity",
        ColourProfiles.colorMatrix(Profile.NATIVE).contentEquals(
            floatArrayOf(
                1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    check(
        "NATIVE LUT is identity",
        ColourProfiles.toneCurve(Profile.NATIVE).contentEquals(IntArray(256) { it }),
    )

    // ---- Matrix shape --------------------------------------------------
    for (profile in Profile.values()) {
        val m = ColourProfiles.colorMatrix(profile)
        check("$profile matrix is 4x5 (20 floats)", m.size == 20)
        check(
            "$profile alpha row is identity, RGB offsets zero",
            m[15] == 0f && m[16] == 0f && m[17] == 0f && m[18] == 1f && m[19] == 0f &&
                m[4] == 0f && m[9] == 0f && m[14] == 0f,
        )
    }
    val naturalM = ColourProfiles.colorMatrix(Profile.NATURAL)
    check(
        "NATURAL row sums = warm gains (R>1, G=1, B<1)",
        abs(naturalM[0] + naturalM[1] + naturalM[2] - 1.025f) < 0.001f &&
            abs(naturalM[5] + naturalM[6] + naturalM[7] - 1.0f) < 0.001f &&
            abs(naturalM[10] + naturalM[11] + naturalM[12] - 0.965f) < 0.001f,
    )
    val mutated = ColourProfiles.colorMatrix(Profile.NATURAL)
    mutated[0] = 99f
    check(
        "colorMatrix returns a fresh array",
        ColourProfiles.colorMatrix(Profile.NATURAL)[0] != 99f,
    )
    val mutatedLut = ColourProfiles.toneCurve(Profile.NATURAL)
    mutatedLut[0] = 99
    check("toneCurve returns a fresh array", ColourProfiles.toneCurve(Profile.NATURAL)[0] != 99)

    // ---- Tone curves ----------------------------------------------------
    for (profile in Profile.values()) {
        val lut = ColourProfiles.toneCurve(profile)
        check("$profile LUT has 256 entries in 0..255",
            lut.size == 256 && lut.all { it in 0..255 })
        check("$profile LUT is monotonic non-decreasing",
            (0 until 255).all { lut[it] <= lut[it + 1] })
    }
    val nLut = ColourProfiles.toneCurve(Profile.NATURAL)
    val vLut = ColourProfiles.toneCurve(Profile.VIVID)
    check("NATURAL shadows lifted (black -> 9, 32 -> ${nLut[32]})",
        nLut[0] == 9 && nLut[32] > 32 + 5)
    check("NATURAL highlights roll off (255 -> 249, slope < 1 near white)",
        nLut[255] == 249 && nLut[255] - nLut[224] < 31 && nLut[224] - nLut[192] < 32)
    check("VIVID lift/roll-off gentler than NATURAL (4 / 253)",
        vLut[0] == 4 && vLut[255] == 253 && vLut[0] < nLut[0] && vLut[255] > nLut[255])
    check("NATURAL midtones lifted slightly (128 -> ${nLut[128]})", nLut[128] in 129..140)

    // ---- The look -------------------------------------------------------
    val grey = one(argb(255, 128, 128, 128), Profile.NATURAL)
    check("NATURAL neutral grey is warm, not yellow ${describe(grey)}",
        rOf(grey) > gOf(grey) && gOf(grey) > bOf(grey) &&
            rOf(grey) - bOf(grey) in 3..14)
    val white = one(argb(255, 240, 240, 240), Profile.NATURAL)
    check("NATURAL near-white warm with roll-off ${describe(white)}",
        rOf(white) > bOf(white) && rOf(white) - bOf(white) <= 16 && rOf(white) <= 249)

    val skinIn = argb(255, 198, 134, 105)
    val skinNatural = one(skinIn, Profile.NATURAL)
    val skinVivid = one(skinIn, Profile.VIVID)
    check("NATURAL skin desaturated vs Samsung pop ${describe(skinIn)} -> ${describe(skinNatural)}",
        saturation(skinNatural) < saturation(skinIn) &&
            rOf(skinNatural) > gOf(skinNatural) && gOf(skinNatural) > bOf(skinNatural))
    check("VIVID skin more saturated than NATURAL ${describe(skinVivid)}",
        saturation(skinVivid) > saturation(skinNatural))

    val neonGreen = argb(255, 0, 200, 0)
    check("NATURAL tames neon green ${describe(one(neonGreen, Profile.NATURAL))}",
        saturation(one(neonGreen, Profile.NATURAL)) < saturation(neonGreen) - 20)
    val colour = argb(255, 90, 140, 60)
    check("VIVID saturation > input > NATURAL for foliage green",
        saturation(one(colour, Profile.VIVID)) > saturation(colour) &&
            saturation(colour) > saturation(one(colour, Profile.NATURAL)))
    check("NATURAL black lifts to dark grey, stays neutral",
        one(argb(255, 0, 0, 0), Profile.NATURAL) == argb(255, 9, 9, 9))
    check("alpha preserved by NATURAL and VIVID",
        aOf(one(argb(77, 200, 100, 50), Profile.NATURAL)) == 77 &&
            aOf(one(argb(77, 200, 100, 50), Profile.VIVID)) == 77)

    // ---- applyToPixels contract -----------------------------------------
    val input = intArrayOf(skinIn, neonGreen)
    val inputCopy = input.copyOf()
    val output = ColourProfiles.applyToPixels(input, Profile.NATURAL)
    check("applyToPixels does not modify its input", input.contentEquals(inputCopy))
    check("applyToPixels empty array -> empty array",
        ColourProfiles.applyToPixels(IntArray(0), Profile.NATURAL).isEmpty())

    // ---- applyToBitmap (via stubs) ---------------------------------------
    val w = 4
    val h = 600 // > 256 rows: exercises the chunked LUT pass
    val srcPixels = IntArray(w * h) { i ->
        argb(255, (i * 7) % 256, (i * 13) % 256, (i * 29) % 256)
    }
    val src = Bitmap.createBitmap(srcPixels, w, h, Bitmap.Config.ARGB_8888)
    val expected = ColourProfiles.applyToPixels(srcPixels, Profile.NATURAL)
    val bitmapOut = ColourProfiles.applyToBitmap(src, Profile.NATURAL)
    var maxDiff = 0
    for (y in 0 until h) for (x in 0 until w) {
        val got = bitmapOut.getPixel(x, y)
        val want = expected[y * w + x]
        maxDiff = maxOf(
            maxDiff, abs(rOf(got) - rOf(want)),
            abs(gOf(got) - gOf(want)), abs(bOf(got) - bOf(want)),
            abs(aOf(got) - aOf(want)),
        )
    }
    check("applyToBitmap matches applyToPixels within rounding (max diff $maxDiff)",
        maxDiff <= 1)
    check("applyToBitmap leaves source untouched",
        (0 until h).all { y -> (0 until w).all { x -> src.getPixel(x, y) == srcPixels[y * w + x] } })
    val nativeCopy = ColourProfiles.applyToBitmap(src, Profile.NATIVE)
    check("NATIVE applyToBitmap returns an equal copy, not the source",
        nativeCopy !== src && nativeCopy.getPixel(1, 1) == src.getPixel(1, 1))

    // ---- GxCameraLayer ----------------------------------------------------
    val sizes = listOf(
        GxCameraLayer.CaptureSize(1920, 1080),
        GxCameraLayer.CaptureSize(4000, 3000),
        GxCameraLayer.CaptureSize(3264, 2448),
    )
    check("pickHighestStream picks 4000x3000",
        GxCameraLayer.pickHighestStream(sizes)?.toString() == "4000x3000")
    check("pickHighestStream honours maxPixels cap",
        GxCameraLayer.pickHighestStream(sizes, maxPixels = 3_000_000)?.toString() == "1920x1080")
    check("pickHighestStream cap below all -> smallest, not failure",
        GxCameraLayer.pickHighestStream(sizes, maxPixels = 1_000_000)?.toString() == "1920x1080")
    check("pickHighestStream empty -> null",
        GxCameraLayer.pickHighestStream(emptyList()) == null)
    check("pickHighestStream aspect tie-break (same pixels, 3:2 preferred)",
        GxCameraLayer.pickHighestStream(
            listOf(
                GxCameraLayer.CaptureSize(4000, 1500), // 6.0 MP, 8:3
                GxCameraLayer.CaptureSize(3000, 2000), // 6.0 MP, 3:2
            ),
            targetAspectRatio = 3.0 / 2.0,
        )?.width == 3000)
    check("pickHighestStream Size-array overload",
        GxCameraLayer.pickHighestStream(arrayOf(Size(1920, 1080), Size(4000, 3000)))
            ?.width == 4000)
    val config = GxCameraLayer.recommendedCaptureConfig(sizes)
    check("recommendedCaptureConfig = highest + Natural + q95",
        config.size?.toString() == "4000x3000" &&
            config.profile == Profile.NATURAL && config.jpegQuality == 95)
    check("profile cycle Natural->Vivid->Native->Natural",
        GxCameraLayer.nextProfile(Profile.NATURAL) == Profile.VIVID &&
            GxCameraLayer.nextProfile(Profile.VIVID) == Profile.NATIVE &&
            GxCameraLayer.nextProfile(Profile.NATIVE) == Profile.NATURAL)
    check("profileFromName parses and falls back to Natural",
        GxCameraLayer.profileFromName("vivid") == Profile.VIVID &&
            GxCameraLayer.profileFromName("bogus") == Profile.NATURAL &&
            GxCameraLayer.profileFromName(null) == Profile.NATURAL)

    val uri = Uri.parse("content://com.geniusx6.gx6cam.fileprovider/photos/IMG_1.jpg")
    val share = GxCameraLayer.buildShareIntent(uri, text = "Shot on Lens GX6")
    check("share intent: ACTION_SEND + jpeg + stream + read grant",
        share.action == Intent.ACTION_SEND && share.type == "image/jpeg" &&
            share.extras[Intent.EXTRA_STREAM] == uri &&
            share.extras[Intent.EXTRA_TEXT] == "Shot on Lens GX6" &&
            share.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    val chooser = GxCameraLayer.buildShareChooser(uri)
    check("share chooser wraps the share intent",
        chooser.chooserTarget?.action == Intent.ACTION_SEND &&
            chooser.chooserTitle == "Share photo")

    // ---- Timing (informational, generous bound) ---------------------------
    val big = IntArray(1_000_000) { argb(255, it % 256, (it / 256) % 256, 128) }
    val start = System.nanoTime()
    ColourProfiles.applyToPixelsInPlace(big, Profile.NATURAL)
    val ms = (System.nanoTime() - start) / 1_000_000
    println("  INFO  applyToPixelsInPlace 1 MP: $ms ms")
    check("1 MP transform under 2000 ms on this JVM", ms < 2000, "took $ms ms")

    println()
    println("$passed passed, $failed failed")
    if (failed > 0) exitProcess(1)
}

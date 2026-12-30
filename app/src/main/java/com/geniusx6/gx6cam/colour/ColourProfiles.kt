// Lens GX6 — colour science
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence (see LICENSE)
//
// GX Natural colour for photos taken on Android hardware: natural
// skin tones, warm whites, a highlight roll-off tone curve, lifted
// shadows, and saturation pulled back from the punchy "Samsung pop"
// default. It is a post-capture colour transform, not a new image
// processor: it cannot change the sensor, lens, auto-exposure,
// white-balance
// metering, HDR frame merging, or noise reduction that produced the
// pixels. See README.md "Honest limits".
package com.geniusx6.gx6cam.colour

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import kotlin.math.roundToInt

/**
 * Colour profiles for Lens GX6.
 *
 * Pipeline (both [applyToPixels] and [applyToBitmap]):
 *   1. a 4x5 colour matrix — saturation, warm-white gains, and a
 *      red/blue "skin and sky" cross-mix (see [colorMatrix]);
 *   2. clamp to 0..255;
 *   3. a per-channel 256-entry tone-curve LUT — lifted shadows and
 *      highlight roll-off (see [toneCurve]).
 *
 * Deliberately absent: any sharpening / convolution kernel. Samsung's
 * default look is partly aggressive edge sharpening, which reads as
 * crunchy halos on hair, text and foliage. Lens GX6 adds none of its
 * own; whatever sharpening the phone's ISP already baked in stays, but
 * we never add a second pass. ("Gentle sharpening avoidance".)
 *
 * Alpha is never touched: the matrix alpha row is identity and the LUT
 * is applied to R, G and B only.
 */
object ColourProfiles {

    enum class Profile {
        /** GX Natural: calmer saturation, warm whites, soft highlights. */
        NATURAL,

        /** Same family, stronger: more saturation and contrast, less lift. */
        VIVID,

        /** Untouched pixels. Identity matrix, identity LUT. */
        NATIVE,
    }

    // ------------------------------------------------------------------
    // Parameters. One row per profile so the look is tunable in one
    // place and the matrix/LUT are derived, not magic numbers.
    // ------------------------------------------------------------------

    private class Params(
        /** Saturation factor: <1 calms Samsung pop, >1 pushes colour. */
        val saturation: Float,
        /** White-balance gains. R>1 and B<1 = warm whites. */
        val gainR: Float,
        val gainG: Float,
        val gainB: Float,
        /**
         * Fraction of the green row mixed into the red row. Pulls
         * saturated reds/oranges toward a less magenta, more skin-like
         * hue and is our (approximate, global) skin-tone protection: a
         * 4x5 matrix cannot select skin hues the way a 3D LUT or
         * HSL-selective edit can, so we desaturate the red channel's
         * purity instead. Same idea, smaller, for blue (sky pop).
         */
        val skinMixR: Float,
        val skyMixB: Float,
        /** Tone curve: output value for input 0 (lifted shadows). */
        val shadowLift: Float,
        /** Tone curve: output value for input 255 (highlight roll-off). */
        val highlightTop: Float,
        /** Tone curve: mid/shadow brightening term (see toneCurve). */
        val brighten: Float,
        /** Tone curve: gentle S-contrast term (see toneCurve). */
        val contrast: Float,
    )

    private fun params(profile: Profile): Params = when (profile) {
        // Saturation 0.86 is the headline move vs Samsung pop; warm
        // gains are small on purpose (neutral 240 -> about 241/236/229,
        // warm, not yellow); black lifts to 9 and white rolls off to
        // 249 so neither end clips hard.
        Profile.NATURAL -> Params(
            saturation = 0.86f,
            gainR = 1.025f, gainG = 1.0f, gainB = 0.965f,
            skinMixR = 0.07f, skyMixB = 0.03f,
            shadowLift = 9f, highlightTop = 249f,
            brighten = 0.06f, contrast = 0.05f,
        )
        // Stronger colour and contrast, barely-there lift, highlights
        // allowed closer to white. Still less neon than a saturated
        // Samsung default on greens/reds because the skin/sky mix and
        // warm gains stay in.
        Profile.VIVID -> Params(
            saturation = 1.12f,
            gainR = 1.018f, gainG = 1.0f, gainB = 0.975f,
            skinMixR = 0.035f, skyMixB = 0.015f,
            shadowLift = 4f, highlightTop = 253f,
            brighten = 0.03f, contrast = 0.20f,
        )
        Profile.NATIVE -> Params(
            saturation = 1.0f,
            gainR = 1.0f, gainG = 1.0f, gainB = 1.0f,
            skinMixR = 0f, skyMixB = 0f,
            shadowLift = 0f, highlightTop = 255f,
            brighten = 0f, contrast = 0f,
        )
    }

    // Rec. 709 luminance weights for the saturation matrix.
    private const val LUM_R = 0.2126f
    private const val LUM_G = 0.7152f
    private const val LUM_B = 0.0722f

    /**
     * The 4x5 colour matrix for [profile], row-major, in Android
     * [ColorMatrix] layout:
     * ```
     * [ a b c d e ]   R' = a*R + b*G + c*B + d*A + e
     * [ f g h i j ]   G' = f*R + g*G + h*B + i*A + j
     * [ k l m n o ]   B' = k*R + l*G + m*B + n*A + o
     * [ p q r s t ]   A' = p*R + q*G + r*B + s*A + t
     * ```
     * Offsets (e, j, o) are zero: shadow lift lives in the tone curve,
     * so it is not applied twice. The alpha row is identity.
     *
     * Construction: standard saturation matrix around Rec.709 luma,
     * then the red row is mixed toward the green row ([Params.skinMixR])
     * and the blue row toward green ([Params.skyMixB]), then each row
     * is scaled by its warm-white gain. Row sums therefore equal the
     * gains, which is exactly what makes a neutral grey come out warm.
     *
     * Returns a fresh array every call; mutating it is safe.
     */
    fun colorMatrix(profile: Profile): FloatArray {
        val p = params(profile)
        if (profile == Profile.NATIVE) {
            return floatArrayOf(
                1f, 0f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f, 0f,
                0f, 0f, 1f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        }
        val s = p.saturation
        val inv = 1f - s
        // Saturation rows.
        var r = floatArrayOf(inv * LUM_R + s, inv * LUM_G, inv * LUM_B)
        val g = floatArrayOf(inv * LUM_R, inv * LUM_G + s, inv * LUM_B)
        var b = floatArrayOf(inv * LUM_R, inv * LUM_G, inv * LUM_B + s)
        // Skin / sky cross-mix toward the green row.
        r = FloatArray(3) { i -> (1f - p.skinMixR) * r[i] + p.skinMixR * g[i] }
        b = FloatArray(3) { i -> (1f - p.skyMixB) * b[i] + p.skyMixB * g[i] }
        // Warm-white gains.
        return floatArrayOf(
            r[0] * p.gainR, r[1] * p.gainR, r[2] * p.gainR, 0f, 0f,
            g[0] * p.gainG, g[1] * p.gainG, g[2] * p.gainG, 0f, 0f,
            b[0] * p.gainB, b[1] * p.gainB, b[2] * p.gainB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /**
     * The 256-entry per-channel tone-curve LUT for [profile]:
     * `toneCurve(profile)[v]` is the output for channel value `v`.
     *
     * Shape, with x = v/255:
     * ```
     * g(x) = x + x(1-x) * (brighten + contrast * (2x-1))
     * y    = shadowLift/255 + (highlightTop-shadowLift)/255 * g(x)
     * ```
     * The `x(1-x)` term vanishes at both ends, so the endpoints are
     * exactly the lift and the roll-off top; [Params.brighten] lifts
     * shadows/midtones; [Params.contrast] is a gentle S (the
     * `x(1-x)(2x-1)` term is smoothstep-minus-identity). Slope at
     * white is `(top-lift)/255 * (1 - brighten - contrast)` < 1, which
     * is the highlight roll-off: near-white detail compresses instead
     * of clipping to flat 255. The curve is monotonic non-decreasing
     * for every profile (asserted in tests).
     *
     * Returns a fresh array every call; mutating it is safe.
     */
    fun toneCurve(profile: Profile): IntArray {
        val p = params(profile)
        if (profile == Profile.NATIVE) return IntArray(256) { it }
        val lift = p.shadowLift / 255f
        val span = (p.highlightTop - p.shadowLift) / 255f
        return IntArray(256) { v ->
            val x = v / 255f
            val g = x + x * (1f - x) * (p.brighten + p.contrast * (2f * x - 1f))
            ((lift + span * g) * 255f).roundToInt().coerceIn(0, 255)
        }
    }

    // Cached LUTs for the hot paths (the public toneCurve() copies).
    private val lutCache = HashMap<Profile, IntArray>()
    private fun lut(profile: Profile): IntArray =
        synchronized(lutCache) { lutCache.getOrPut(profile) { toneCurve(profile) } }

    /**
     * Pure pixel transform: applies [profile] to packed ARGB ints
     * (`0xAARRGGBB`, the [Bitmap.getPixels] format) and returns a
     * **new** array; [pixels] is not modified. No Android types, so
     * this is unit-testable on a plain JVM (see tests/).
     *
     * Matrix first, clamp, then LUT — the same order and clamping as
     * [applyToBitmap], so the two agree to within rounding (±1).
     */
    fun applyToPixels(pixels: IntArray, profile: Profile): IntArray {
        val out = pixels.copyOf()
        applyToPixelsInPlace(out, profile)
        return out
    }

    /** In-place variant of [applyToPixels] for large buffers. */
    fun applyToPixelsInPlace(pixels: IntArray, profile: Profile) {
        if (profile == Profile.NATIVE || pixels.isEmpty()) return
        val m = colorMatrix(profile)
        val lut = lut(profile)
        // Hoist matrix terms out of the loop; no per-pixel allocation.
        val m00 = m[0]; val m01 = m[1]; val m02 = m[2]
        val m10 = m[5]; val m11 = m[6]; val m12 = m[7]
        val m20 = m[10]; val m21 = m[11]; val m22 = m[12]
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val nr = lut[clamp255((m00 * r + m01 * g + m02 * b).roundToInt())]
            val ng = lut[clamp255((m10 * r + m11 * g + m12 * b).roundToInt())]
            val nb = lut[clamp255((m20 * r + m21 * g + m22 * b).roundToInt())]
            pixels[i] = (px and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    private fun clamp255(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v

    /**
     * Applies [profile] to [src] and returns a **new** ARGB_8888
     * [Bitmap]; [src] is never modified (and never recycled — the
     * caller owns both bitmaps). Even [Profile.NATIVE] returns a copy,
     * so callers can treat the result uniformly.
     *
     * Implementation: one [Canvas] draw with a [ColorMatrixColorFilter]
     * does the matrix stage (hardware-accelerated where the canvas
     * allows), then the tone-curve LUT is applied in place in row
     * chunks so a full-resolution photo never needs a second
     * full-size pixel array. No sharpening pass (see class doc).
     *
     * Note: a HARDWARE-config source bitmap cannot be read back with
     * getPixels; drawing it into our ARGB_8888 output first is exactly
     * what makes this work for such sources.
     */
    fun applyToBitmap(src: Bitmap, profile: Profile): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        if (profile != Profile.NATIVE) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(colorMatrix(profile)))
        }
        Canvas(out).drawBitmap(src, 0f, 0f, paint)
        if (profile == Profile.NATIVE) return out

        val lut = lut(profile)
        val width = out.width
        val chunkRows = 256
        val buffer = IntArray(width * minOf(chunkRows, out.height))
        var y = 0
        while (y < out.height) {
            val rows = minOf(chunkRows, out.height - y)
            out.getPixels(buffer, 0, width, 0, y, width, rows)
            val count = width * rows
            for (i in 0 until count) {
                val px = buffer[i]
                val nr = lut[(px shr 16) and 0xFF]
                val ng = lut[(px shr 8) and 0xFF]
                val nb = lut[px and 0xFF]
                buffer[i] = (px and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
            }
            out.setPixels(buffer, 0, width, 0, y, width, rows)
            y += rows
        }
        return out
    }
}

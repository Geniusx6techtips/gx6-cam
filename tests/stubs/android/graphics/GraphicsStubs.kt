// TEST-ONLY Android stubs — never ship these in the app.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
//
// Minimal JVM stand-ins for the android.graphics types ColourProfiles
// uses, so the real ColourProfiles.kt (including applyToBitmap) can be
// compiled and run under plain kotlinc/java in tests/. The stub Canvas
// really applies the Paint's colour matrix to the pixels, so the
// bitmap path is genuinely exercised, not mocked away. Signatures
// mirror the real Android API for the members used.
package android.graphics

import kotlin.math.roundToInt

class Bitmap private constructor(
    val width: Int,
    val height: Int,
    val config: Config?,
    private val pixels: IntArray,
) {
    enum class Config { ARGB_8888, RGB_565, ALPHA_8, HARDWARE }

    fun getPixel(x: Int, y: Int): Int = pixels[y * width + x]
    fun setPixel(x: Int, y: Int, color: Int) {
        pixels[y * width + x] = color
    }

    fun getPixels(
        out: IntArray, offset: Int, stride: Int,
        x: Int, y: Int, w: Int, h: Int,
    ) {
        for (row in 0 until h) {
            System.arraycopy(pixels, (y + row) * width + x, out, offset + row * stride, w)
        }
    }

    fun setPixels(
        src: IntArray, offset: Int, stride: Int,
        x: Int, y: Int, w: Int, h: Int,
    ) {
        for (row in 0 until h) {
            System.arraycopy(src, offset + row * stride, pixels, (y + row) * width + x, w)
        }
    }

    companion object {
        fun createBitmap(width: Int, height: Int, config: Config): Bitmap =
            Bitmap(width, height, config, IntArray(width * height))

        fun createBitmap(colors: IntArray, width: Int, height: Int, config: Config): Bitmap =
            Bitmap(width, height, config, colors.copyOf())
    }
}

open class ColorFilter

class ColorMatrix(val array: FloatArray) {
    constructor() : this(
        floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

class ColorMatrixColorFilter(val colorMatrix: ColorMatrix) : ColorFilter()

class Paint {
    var colorFilter: ColorFilter? = null
}

class Canvas(private val target: Bitmap) {
    fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) {
        val matrix = (paint?.colorFilter as? ColorMatrixColorFilter)?.colorMatrix?.array
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val tx = x + left.toInt()
                val ty = y + top.toInt()
                if (tx !in 0 until target.width || ty !in 0 until target.height) continue
                target.setPixel(tx, ty, if (matrix == null) px else applyMatrix(px, matrix))
            }
        }
    }

    private fun applyMatrix(px: Int, m: FloatArray): Int {
        val a = (px ushr 24) and 0xFF
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        fun channel(row: Int): Int {
            val v = m[row] * r + m[row + 1] * g + m[row + 2] * b +
                m[row + 3] * a + m[row + 4]
            return v.roundToInt().coerceIn(0, 255)
        }
        return (channel(15) shl 24) or (channel(0) shl 16) or
            (channel(5) shl 8) or channel(10)
    }
}

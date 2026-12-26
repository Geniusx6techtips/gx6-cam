// TEST-ONLY Android stub — never ship in the app.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package android.util

class Size(val width: Int, val height: Int) {
    override fun toString(): String = "${width}x$height"
    override fun equals(other: Any?): Boolean =
        other is Size && other.width == width && other.height == height
    override fun hashCode(): Int = width * 31 + height
}

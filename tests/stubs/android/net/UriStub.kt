// TEST-ONLY Android stub — never ship in the app.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package android.net

class Uri private constructor(private val value: String) {
    override fun toString(): String = value
    override fun equals(other: Any?): Boolean = other is Uri && other.value == value
    override fun hashCode(): Int = value.hashCode()

    companion object {
        fun parse(value: String): Uri = Uri(value)
    }
}

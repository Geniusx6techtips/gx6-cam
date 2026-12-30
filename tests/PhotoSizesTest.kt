// Lens GX6 — megapixel selector + USB webcam verdict tests (pure JVM).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
import com.geniusx6.gx6cam.camera.PhotoSizes
import com.geniusx6.gx6cam.camera.UsbWebcam

private var checks = 0
private fun check(cond: Boolean, msg: String) {
    checks++
    if (!cond) throw AssertionError("FAIL: $msg")
}

fun main() {
    // Galaxy Ultra-style: 200MP high-res + 50/12MP normal + many dupes.
    val normal = listOf(
        8160 to 6120,   // ~50 MP 4:3
        4000 to 3000,   // 12 MP 4:3
        3840 to 2160,   // 8.3 MP 16:9
        3000 to 3000,   // 9 MP 1:1
        3264 to 2448,   // 8 MP 4:3
        2048 to 1536,   // 3.1 MP 4:3
        640 to 480      // too small, filtered
    )
    val highRes = listOf(16320 to 12240)  // 200 MP 4:3

    val full = PhotoSizes.options(normal, highRes, PhotoSizes.Aspect.FULL)
    check(full.isNotEmpty(), "full options exist")
    check(full.first().mpLabel == "200 MP", "default best = 200 MP, got ${full.first().mpLabel}")
    check(full.first().highRes, "200 MP flagged high-res")
    check(full.map { it.mpLabel }.contains("50 MP"), "50 MP offered: ${full.map { it.mpLabel }}")
    check(full.map { it.mpLabel }.contains("12 MP"), "12 MP offered: ${full.map { it.mpLabel }}")
    check(full.all { it.aspectLabel == "4:3" }, "full aspect = native 4:3")
    check(full.size <= 5, "ladder capped")
    check(full.zipWithNext().all { (a, b) -> a.pixels > b.pixels }, "descending")

    val wide = PhotoSizes.options(normal, highRes, PhotoSizes.Aspect.R169)
    check(wide.isNotEmpty() && wide.all { it.aspectLabel == "16:9" }, "16:9 only")
    val square = PhotoSizes.options(normal, highRes, PhotoSizes.Aspect.R11)
    check(square.size == 1 && square.first().mpLabel == "9 MP", "1:1 single")

    val aspects = PhotoSizes.availableAspects(normal, highRes)
    check(PhotoSizes.Aspect.FULL in aspects, "full aspect available")
    check(PhotoSizes.Aspect.R169 in aspects, "16:9 available")
    check(PhotoSizes.Aspect.R11 in aspects, "1:1 available")
    check(PhotoSizes.Aspect.R43 !in aspects, "4:3 == full, not duplicated")

    // No high-res phone: default is its real max, nothing invented.
    val plain = PhotoSizes.options(listOf(4000 to 3000, 3264 to 2448), emptyList())
    check(plain.first().mpLabel == "12 MP" && !plain.first().highRes, "plain max 12 MP")

    // Resolve: exact, closest, default.
    check(PhotoSizes.resolve(full, 4000, 3000)?.mpLabel == "12 MP", "resolve exact")
    check(PhotoSizes.resolve(full, 0, 0)?.mpLabel == "200 MP", "resolve default best")
    check(PhotoSizes.resolve(full, 8000, 6000)?.mpLabel == "50 MP", "resolve closest")
    check(PhotoSizes.resolve(emptyList(), 4000, 3000) == null, "resolve empty")

    check(PhotoSizes.aspectLabel(4f / 3f) == "4:3", "aspect 4:3")
    check(PhotoSizes.aspectLabel(16f / 9f) == "16:9", "aspect 16:9")

    // USB webcam verdicts.
    check(UsbWebcam.verdict(35, true, true).contains("supports"), "S26-class supported")
    check(UsbWebcam.verdict(35, null, true).contains("supports"), "service present supported")
    check(UsbWebcam.verdict(35, false, false).contains("not enabled"), "maker disabled honest")
    check(UsbWebcam.verdict(33, true, true).contains("Android 14"), "old Android honest")

    // Top-bar labels: 200M 50M 24M 12M style.
    val with24 = PhotoSizes.options(
        listOf(8160 to 6120, 5712 to 4284, 4000 to 3000), highRes)
    check(with24.map { it.topLabel } == listOf("200M", "50M", "24M", "12M"),
        "top bar 200/50/24/12 got ${with24.map { it.topLabel }}")

    println("PhotoSizes+UsbWebcam tests: $checks/$checks passed")
}

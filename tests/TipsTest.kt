// Lens GX6 — one-time tip logic tests (v1.5).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
import com.geniusx6.gx6cam.ui.Tips

private var checks = 0
private fun check(cond: Boolean, msg: String) {
    checks++
    if (!cond) throw AssertionError("FAILED: $msg")
}

fun main() {
    check(Tips.all.size == 5, "five tips")
    check(Tips.all.map { it.id }.distinct().size == Tips.all.size, "tip ids unique")
    check(Tips.all.all { it.title.isNotBlank() && it.body.isNotBlank() },
        "every tip has title and body")

    // Fresh install: first tip.
    check(Tips.nextTip(emptySet(), emptySet())?.id == "lenses",
        "fresh install shows first tip")

    // "Got it" (seen forever) advances to the next unseen tip.
    check(Tips.nextTip(setOf("lenses"), emptySet())?.id == "megapixels",
        "seen tip is skipped forever")

    // "Show next time" (deferred this launch) skips for now only:
    // same tip returns next launch when the deferred set is empty.
    check(Tips.nextTip(emptySet(), setOf("lenses"))?.id == "megapixels",
        "deferred tip hidden this launch")
    check(Tips.nextTip(emptySet(), emptySet())?.id == "lenses",
        "deferred tip returns next launch")

    // All seen or deferred: nothing shows.
    val allIds = Tips.all.map { it.id }.toSet()
    check(Tips.nextTip(allIds, emptySet()) == null, "all seen shows nothing")
    check(Tips.nextTip(emptySet(), allIds) == null, "all deferred shows nothing")
    check(Tips.nextTip(setOf("lenses", "megapixels", "focus-zoom"),
        setOf("share-original", "privacy-updates")) == null,
        "seen + deferred covering all shows nothing")

    // Preference keys are stable and namespaced.
    check(Tips.seenKey("lenses") == "tip_seen_lenses", "seen key namespaced")
    val seen = Tips.seenIds { key -> key == "tip_seen_lenses" || key == "tip_seen_privacy-updates" }
    check(seen == setOf("lenses", "privacy-updates"), "seenIds reads only true keys")

    println("TipsTest: $checks checks passed")
}

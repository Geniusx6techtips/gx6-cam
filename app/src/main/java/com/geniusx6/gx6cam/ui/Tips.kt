// Lens GX6 — one-time dismissible tips (v1.5). Pure logic, unit-tested
// in tests/TipsTest.kt; MainActivity owns the card and persistence.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
//
// Rules: one tip per launch, only over a live viewfinder (never while
// recording, never over a sheet or the permission screen).
// "Got it" marks the tip seen forever. "Show next time" hides it for
// this launch only — it comes back next launch, unmarked. Settings →
// Help can reset every tip. No tip ever blocks the shutter: the card
// sits above the bottom bar and both buttons are 48dp+.
package com.geniusx6.gx6cam.ui

object Tips {

    data class Tip(val id: String, val title: String, val body: String)

    val all: List<Tip> = listOf(
        Tip(
            "lenses",
            "Your real lenses are one tap away",
            "The .6 · 1× · 2 · 3 · 5 pills switch the phone's actual " +
                "lenses — not digital zoom. Tapping the active lens " +
                "resets pinch zoom."
        ),
        Tip(
            "megapixels",
            "Pick your megapixels up top",
            "The 200M · 50M · 24M · 12M bar lists only sizes this lens " +
                "really supports. Largest is best quality; smaller " +
                "shoots faster and shares quicker."
        ),
        Tip(
            "focus-zoom",
            "Tap to focus, pinch to zoom",
            "Tap anywhere to focus and expose there. Pinch to zoom, " +
                "or double-tap to jump to 2× and back."
        ),
        Tip(
            "share-original",
            "Share the original file",
            "Long-press the thumbnail to share the untouched " +
                "full-quality file — the only compression is the one " +
                "the receiving app does on upload."
        ),
        Tip(
            "privacy-updates",
            "Private by design",
            "No accounts, no ads, no tracking. Internet is used only " +
                "to check GitHub for updates — your photos never " +
                "leave this phone unless you share them."
        )
    )

    /**
     * First tip that is neither seen forever ([seenIds]) nor put off
     * for this launch ([deferredIds]). Null when all are done.
     */
    fun nextTip(seenIds: Set<String>, deferredIds: Set<String>): Tip? =
        all.firstOrNull { it.id !in seenIds && it.id !in deferredIds }

    /** Preference key marking a tip seen forever ("Got it"). */
    fun seenKey(tipId: String): String = "tip_seen_$tipId"

    fun seenIds(isSeen: (String) -> Boolean): Set<String> =
        all.map { it.id }.filter { isSeen(seenKey(it)) }.toSet()
}

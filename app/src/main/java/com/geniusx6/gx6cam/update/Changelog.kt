// GX6 Cam — in-app "What's new" (v1.4).
//
// Short, plain-language history shown in Settings. Keep the top entry
// in step with CHANGELOG.md and the GitHub release notes each release
// (see RELEASING.md) — the update prompt summarises the release notes,
// this list is what users read after updating.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.update

object Changelog {

    data class Entry(val version: String, val date: String, val notes: String)

    val entries: List<Entry> = listOf(
        Entry(
            "1.4", "2026-12-29",
            "In-app updates: GX6 Cam now checks GitHub for a newer " +
                "version in the background (at most once every 6 hours, " +
                "never while you're shooting) and offers Download & " +
                "install with the changelog. Settings gains Check for " +
                "updates and this What's new list. Internet is used " +
                "only for that GitHub update check — no tracking, no " +
                "analytics, no accounts, and your photos never leave " +
                "your phone. Also new: the GX6 family icon, GX " +
                "Natural colour wording, and About + open-source " +
                "licences in Settings."
        ),
        Entry(
            "1.3", "2026-12-27",
            "Samsung lens fix: hidden lenses (.6/3/5) are reached via " +
                "zoom ratio on the main camera instead of opening " +
                "physical IDs that threw errors. Megapixel selector " +
                "moved to the top of the viewfinder. New device-scan " +
                "recommendation with one-tap Apply Recommended."
        ),
        Entry(
            "1.2", "2026-12-27",
            "Megapixel selector scanning the real sizes each lens " +
                "supports (200 MP class where Android exposes it), " +
                "aspect options, choice remembered per lens. USB " +
                "Webcam mode: native UVC only, exact steps in-app."
        ),
        Entry(
            "1.1", "2026-12-27",
            "Clean viewfinder redesign: top icon bar, lens pills " +
                "mapped to the real lenses, mode carousel (Slo-mo, " +
                "Video, Photo, Portrait, Night), big shutter, HDR " +
                "toggle, real high-speed slo-mo where supported."
        ),
        Entry(
            "1.0", "2026-12-27",
            "First release: native Camera2 at maximum size, 4K video " +
                "where supported, Natural/Vivid/Native colour " +
                "profiles, original-file sharing so the only " +
                "compression is the receiving app's."
        )
    )
}

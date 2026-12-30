// Lens GX6 — in-app "What's new" (v1.5).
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
            "1.5", "2026-12-30",
            "Same app, new name Lens GX6 (formerly GX6 Cam) — " +
                "installs in place, settings and media kept. " +
                "Professional polish: GX design system throughout — " +
                "consistent bars, cards, buttons, type and spacing, " +
                "bigger 48dp touch targets and clearer screen-reader " +
                "labels. Settings is tidied into cards with an " +
                "Appearance choice (System / Dark / Light for " +
                "settings and dialogs; the viewfinder stays dark " +
                "over your preview), a Help section, and About + " +
                "licences in their own cards. Honest loading, empty " +
                "and error states: an Opening camera indicator, a " +
                "plain-English error card with Retry if the camera " +
                "is busy, and a clear no-captures state. One-time " +
                "tips over the viewfinder — Got it dismisses for " +
                "good, Show next time brings a tip back next " +
                "launch. Subtle animations that respect your " +
                "reduce-motion setting. Camera, updater and privacy " +
                "are unchanged: internet is still only for the " +
                "GitHub update check, and your photos never leave " +
                "your phone unless you share them."
        ),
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

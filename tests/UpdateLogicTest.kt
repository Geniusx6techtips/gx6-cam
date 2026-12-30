// Lens GX6 — in-app updater logic tests (pure JVM).
// Version compare, GitHub release JSON parsing, APK asset selection
// (established gx6-cam-vX.Y-release.apk naming only) and release-notes
// summarising for the update prompt.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package com.geniusx6.gx6cam.tests

import com.geniusx6.gx6cam.update.Changelog
import com.geniusx6.gx6cam.update.ReleaseAsset
import com.geniusx6.gx6cam.update.UpdateLogic

private var checks = 0
private fun check(cond: Boolean, msg: String) {
    checks++
    if (!cond) throw AssertionError("FAIL: $msg")
}

private fun asset(name: String, url: String = "https://github.com/x/$name") =
    ReleaseAsset(name, url, 1_000_000L)

fun main() {
    // ---- version parsing / comparison ----
    check(UpdateLogic.versionParts("v1.4.0") == listOf(1, 4, 0), "v1.4.0 parts")
    check(UpdateLogic.versionParts("1.4") == listOf(1, 4), "1.4 parts")
    check(UpdateLogic.versionParts("V2.10.1") == listOf(2, 10, 1), "V2.10.1 parts")
    check(UpdateLogic.versionParts("1.5-beta") == listOf(1, 5), "suffix ignored")
    check(UpdateLogic.versionParts("release-1.4") == null, "non-numeric start rejected")
    check(UpdateLogic.versionParts("") == null, "empty rejected")
    check(UpdateLogic.cleanVersion("v1.4.0") == "1.4.0", "clean v1.4.0")
    check(UpdateLogic.compareVersions("1.10", "1.9")!! > 0, "1.10 > 1.9 numeric")
    check(UpdateLogic.compareVersions("1.4.0", "1.4") == 0, "1.4.0 == 1.4 (tag style)")
    check(UpdateLogic.compareVersions("v1.3.0", "1.4")!! < 0, "1.3.0 < 1.4")
    check(UpdateLogic.compareVersions("junk", "1.4") == null, "unparseable compare null")
    check(UpdateLogic.isNewer("1.5.0", "1.4"), "1.5.0 newer than 1.4")
    check(!UpdateLogic.isNewer("1.4.0", "1.4"), "same version not newer")
    check(!UpdateLogic.isNewer("1.3.0", "1.4"), "older not newer")
    check(!UpdateLogic.isNewer("junk", "1.4"), "junk never prompts")

    // ---- APK asset selection: established naming only ----
    val sums = asset("SHA256SUMS.txt")
    val release = asset("gx6-cam-v1.4-release.apk")
    check(UpdateLogic.selectApkAsset(listOf(sums, release)) == release,
        "picks gx6-cam-v1.4-release.apk over SHA256SUMS.txt")
    check(UpdateLogic.selectApkAsset(
        listOf(asset("gx6-cam-v1.4-debug.apk"), release)) == release,
        "release asset preferred over debug asset")
    check(UpdateLogic.selectApkAsset(listOf(asset("some-other-app.apk"))) == null,
        "differently-named apk never picked")
    check(UpdateLogic.selectApkAsset(listOf(sums)) == null, "no apk -> null")
    check(UpdateLogic.selectApkAsset(emptyList()) == null, "no assets -> null")
    check(UpdateLogic.selectApkAsset(listOf(
        asset("gx6-cam-v1.4-release.apk", "http://insecure.example/x.apk"))) == null,
        "non-https download URL rejected")

    // ---- GitHub latest-release JSON parsing ----
    val json = """
        {"tag_name":"v1.5.0","name":"Lens GX6 v1.5.0 — test",
         "body":"Created by GeniusX6 (Adhip Pandey).\n\n- Faster lens switch\n- **Bug fixes**",
         "assets":[
           {"name":"SHA256SUMS.txt","browser_download_url":"https://github.com/Geniusx6techtips/gx6-cam/releases/download/v1.5.0/SHA256SUMS.txt","size":120},
           {"name":"gx6-cam-v1.5-release.apk","browser_download_url":"https://github.com/Geniusx6techtips/gx6-cam/releases/download/v1.5.0/gx6-cam-v1.5-release.apk","size":1100000}
         ]}
    """.trimIndent()
    val parsed = UpdateLogic.parseRelease(json)
    check(parsed != null, "release JSON parses")
    check(parsed!!.tag == "v1.5.0" && parsed.version == "1.5.0", "tag/version parsed")
    check(parsed.title.contains("Lens GX6 v1.5.0"), "title parsed")
    check(parsed.apk?.name == "gx6-cam-v1.5-release.apk", "apk asset chosen from JSON")
    check(parsed.apk?.sizeBytes == 1100000L, "asset size parsed")
    check(UpdateLogic.isNewer(parsed.version, "1.4"), "parsed release is an update for 1.4")

    check(UpdateLogic.parseRelease("not json") == null, "malformed JSON -> null")
    check(UpdateLogic.parseRelease("""{"name":"no tag"}""") == null, "missing tag -> null")
    check(UpdateLogic.parseRelease("""{"tag_name":"nightly"}""") == null,
        "non-version tag -> null")
    val noApk = UpdateLogic.parseRelease(
        """{"tag_name":"v1.5.0","name":"x","body":"y","assets":[]}""")
    check(noApk != null && noApk.apk == null, "release without APK parses, apk null")

    // ---- release-notes summary for the prompt ----
    val summary = UpdateLogic.notesSummary(
        "## What's new\n\n- Faster **lens** switch\n- `Bug` fixes\n\n" +
            "See [the changelog](https://example.com) for detail.")
    check(summary.contains("What's new"), "heading kept, markers stripped: $summary")
    check(summary.contains("• Faster lens switch"), "bullet + bold stripped: $summary")
    check(!summary.contains("**") && !summary.contains("`"), "no markdown markers left")
    check(summary.contains("the changelog"), "link text kept")
    check(UpdateLogic.notesSummary("") == "", "empty notes -> empty summary")
    val long = UpdateLogic.notesSummary((1..20).joinToString("\n") { "- line $it" })
    check(long.lines().size <= 7 && long.endsWith("…"), "long notes capped: $long")

    // ---- in-app changelog ----
    check(Changelog.entries.first().version == "1.5", "what's new top entry is 1.5")
    check(Changelog.entries.map { it.version } ==
        listOf("1.5", "1.4", "1.3", "1.2", "1.1", "1.0"), "what's new covers 1.0-1.5")
    check(Changelog.entries.all { it.notes.isNotBlank() }, "every entry has notes")

    println("UpdateLogicTest: $checks checks passed")
}

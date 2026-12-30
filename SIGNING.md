# Lens GX6 — signing

Created by GeniusX6 (Adhip Pandey). Free and unlimited. Same process
as the other GX6 apps; each app gets its **own** keystore and alias —
never reuse the GX6 Remote key for Lens GX6.

## Debug vs release

`./build-apk.sh` always produces a debug-signed APK at
`app/build/outputs/apk/debug/app-debug.apk`, fine for
sideloading/testing.

For a release-signed APK (the one users should install long-term, so
updates install over the top), place the owner's private keystore at:

```
release-keystore/gx6-cam-release.keystore
release-keystore/keystore.properties   # keystore_password=…  key_alias=gx6cam
```

That folder is gitignored (`.gitignore` covers `release-keystore/`,
`*.keystore`, `*.jks`, `keystore.properties`) — **never commit the
keystore or its password**, and never paste either into chat, issues
or logs. When both files are present the build also emits
`app/build/outputs/apk/release/gx6-cam-vX.Y-release.apk`.
The full publish flow (tag `vX.Y.0`, asset name, checksums, updater
verification) is in `RELEASING.md`.

Note: switching from debug-signed to release-signed changes the
signing certificate, so Android refuses in-place upgrade — uninstall
the debug build once, then install the release build. All later
release builds upgrade normally.

## Keystore rules

- **One key per app**, alias `gx6cam`, RSA 4096, long validity,
  CN=GeniusX6 (Adhip Pandey). Generate once, e.g.:

  ```bash
  keytool -genkeypair -v \
    -keystore release-keystore/gx6-cam-release.keystore \
    -alias gx6cam -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=GeniusX6 (Adhip Pandey)"
  chmod 600 release-keystore/*
  ```

- **Backup rule:** copy the whole `release-keystore/` folder to two
  offline places (e.g. encrypted USB + password-manager attachment).
  If this key is lost, Android will refuse updates signed with a new
  key — users must uninstall/reinstall, and Play listing continuity
  is lost. If it leaks, anyone can sign fake "updates" — guard it
  like a password.
- The certificate SHA-256 fingerprint is recorded at the bottom of
  this file (`apksigner verify --print-certs <apk>`), so users can
  verify downloads. Every release must match it exactly.

## Play Protect warnings — honest version

Sideloaded APKs from outside Google Play get a Play Protect warning
("unknown app / not verified"), especially debug-signed builds with
no install reputation. **Release signing is step 1, not a full
cure:** a release-signed sideload can still warn until the app is
distributed through Google Play or F-Droid and builds reputation.
Never tell users the warning is "gone" for a direct APK download.

Distribution paths that remove the warning properly:

1. **Google Play Console** — developer account (one-off US$25),
   upload an AAB signed with the release/upload key, enrol in Play
   App Signing, internal testing → production. Complete the
   data-safety form honestly (Lens GX6: no account, no tracking,
   photos stay on device unless the user shares them; internet is
   used only for the GitHub update check/download).
2. **F-Droid** — the app builds from source with free tools (Kotlin,
   zero proprietary dependencies), so it is F-Droid eligible; F-Droid
   builds and signs with its own key, so its signature differs from
   Play/GitHub releases — users pick one source and stay with it.
3. **GitHub Releases** — release-signed APK + SHA-256 in the release
   notes; warn honestly that Android may still show Play Protect
   "unknown app" on first install: *More details → Install anyway*
   only if the checksum matches.

Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.

## Release certificate (v1.0, 2026-12-27)

SHA-256: `18:71:4E:8F:DF:A9:59:E8:6C:14:A2:87:56:C3:F8:54:AD:0E:51:9F:26:7E:96:70:CC:36:40:9E:34:A5:21:F3`

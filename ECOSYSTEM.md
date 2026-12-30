# The GX6 Ecosystem

**Created by GeniusX6 (Adhip Pandey)** · Free and unlimited

GX6 is a family of apps built on one idea: **your device, your data,
your keys — no account required.** Every GX6 app works fully offline
and fully free, with no ads, no tracking, no watermark and no feature
locks. Where apps talk to each other, they do it with keys that live
on your devices, over connections you control, with self-hosting as a
first-class option instead of an afterthought.

This document is the design. Where something is not built yet, it says
so. Where a platform limit cannot be engineered around, it says that
too.

---

## 1. Principles

1. **No account to start.** Install, open, use. Identity (below) is a
   key on your device, created locally, never registered anywhere.
2. **Local first.** Your photos, files, messages and settings live on
   your device (or your home server). Sync is opt-in, end-to-end
   encrypted, and self-hostable.
3. **Free and unlimited.** No subscriptions, no "pro" unlock, no
   per-photo/per-minute metering. If a feature exists, everyone gets
   it.
4. **Honest status.** Every screen answers "is it working?" in plain
   English. No fake progress, no silent failures, no marketing claims
   the hardware can't back (see Lens GX6's "Honest limits").
5. **One hand.** One design system, shared layers (camera, identity,
   sync), so every GX6 app feels like it came from the same maker —
   because it did.

## 2. GX6 ID — free, accountless, device-key identity

GX6 ID is not an account. There is no username, no password, no email,
and no GX6 server holding a list of users. Your identity is a
cryptographic keypair generated on your device:

- **Identity keypair** (Ed25519 for signing, X25519 for key
  agreement), generated on first use. The public key — shown as a
  short fingerprint and a QR code — *is* your GX6 ID. You share it the
  way you share a phone number: in person, by QR, or by pasting the
  fingerprint into a message.
- **Device keys.** Each device (phone, PC, home server) generates its
  own keypair, held in the platform keystore (Android Keystore /
  StrongBox where available, so the private key never leaves secure
  hardware). Your identity key signs a small certificate saying "this
  device speaks for me", so other GX6 apps can verify a device
  belongs to your GX6 ID without any server lookup.
- **Pairing** is explicit and physical: scan a QR code, compare the
  fingerprint words, approve on the device you already trust. No
  "sign in with…" and no silent enrolment.
- **Revocation** is a signed statement from your identity key ("device
  X is no longer mine"), shared to your contacts/devices on next
  sync. A lost phone can be cut off without changing your identity.
- **Recovery, honestly.** Because there is no server, there is no
  password reset. GX6 ID offers an encrypted backup of the identity
  key (passphrase-protected export / recovery phrase) that you store
  where you choose. **If you lose every device and the backup, the
  identity is gone** — that is the real price of accountless design,
  and the app must say so in plain words at setup, not bury it.
  Device keys in secure hardware are non-exportable by design; the
  identity key is the one you back up, and it only ever signs device
  certificates and revocations.
- **What it is used for:** proving a GX6 Remote session is really your
  PC, encrypting GX6 Connect calls/messages to the right person,
  signing sync data so a relay (even a hostile one) cannot forge it,
  and recognising your own devices across apps. It is never used for
  advertising, analytics or lock-in: leave any time, your data and
  keys are already yours.

## 3. GX design system

One visual language across the suite (full spec in the GX design
system doc):

- **Colours:** gx-black `#070A12` surfaces, GX red `#E8262D` for
  identity and the one primary action per screen, GX green `#22C55E`
  for "alive / healthy / go". Red and green are never the only signal
  (icon + label too) — colour-blindness is common.
- **Type & targets:** Inter/Roboto, sentence case, minimum 48dp touch
  targets, plain-English labels ("Connect", not "Initiate session").
- **Icons:** one family, distinct mark per app — Lens GX6 is a lens
  with a red/green aperture; GX6 Remote is a monitor and cursor. Same
  colours, never the same silhouette, so apps are tellable apart at
  48px on a home screen.
- **Honest states:** green means verified healthy, red means broken,
  grey means unknown. Nothing spins forever pretending.

## 4. The app suite

| App | What it does | Shared layers |
|---|---|---|
| **GX6 Remote** | Control your PC from your phone, E2E-encrypted, over your own network/Tailscale | GX6 ID, design system |
| **Lens GX6** (formerly GX6 Cam) | Full-quality camera with GX Natural colour (Natural/Vivid/Native), original-file sharing | Camera layer, design system |
| **GX6 Connect** | Phone-to-phone calling/messaging by GX6 ID — tap a person, it rings; no phone number, no account, nobody pays per call | GX6 ID, sync, camera layer (video) |
| **GX6 Sentinel** | Watch and maintain your home server: health, updates, services, alerts | GX6 ID, design system |
| **GX6 Turbo** | Fast local AI inference on your own GPU/CPU — your prompts never leave the machine | Design system |
| **GX6 Assistant** | Offline assistant on your own hardware: chat, memory, allowlisted tools with approval gates | Turbo, GX6 ID (device trust) |
| **GX6 Video Editor** | Local video editing: drop raw footage in, get a clean cut out, all on your GPU | Camera layer (colour), Turbo |

Status honesty: Remote, Cam, Turbo, Assistant, Video Editor and
GX6 Sentinel exist in working form; Connect is in design/development
(native interop with other makers' video-calling services is
impossible — no public API — so Connect is GX6-to-GX6, and will
say so). Nothing in this table is a
promise of a release date.

## 5. Shared camera layer

One camera pipeline for every GX6 app that touches photos or video
(`sdk/` in this repo, `GxCameraLayer.kt`):

- **Colour:** the Lens GX6 profiles (Natural/Vivid/Native) — same
  matrix + tone curve everywhere, so a photo shot in Connect, Cam or
  the Video Editor has the same colour character.
- **Capture policy:** highest stream the sensor offers, downscale
  later; JPEG quality 95 default. A smaller capture can never be
  un-shrunk.
- **Sharing:** original-file share intents via FileProvider, so the
  only compression is whatever the receiving app does on upload.

Apps consume it as a Gradle module or copy the two source files in —
no third-party app libraries either way (the Kotlin standard
library is bundled — see THIRD-PARTY-LICENSES.md).

## 6. Sync — E2E, self-host first

Sync exists only where an app genuinely needs it (settings, device
lists, Connect messages), and follows three rules:

1. **End-to-end encrypted.** Data is encrypted on the sending device
   to the receiving devices' keys (GX6 ID device certificates) and
   signed. Any relay in the middle sees ciphertext and as little
   metadata as the transport allows.
2. **Self-host options are first-class:** your home server/NAS (the
   GX6 Sentinel box is the natural home), your own VPS, or direct
   device-to-device on your LAN/Tailscale with no server at all. A
   GX6-run relay, if offered, is a dumb ciphertext pipe — convenient,
   never required, and unable to read or forge your data.
3. **Local first, conflict-honest.** Apps work fully offline; sync
   merges when a path exists. Where two devices changed the same
   thing, the app shows the conflict in plain English instead of
   silently picking a winner with your data.

No sync account, no GX6 cloud holding your photos. If you never turn
sync on, nothing leaves the device.

## 7. Roadmap to GX6 OS

The long-term goal is a phone that feels GX6 from the home screen
down. Two steps, in order, because the second is genuinely hard:

### Step 1 — GX6 Launcher (first)

A home-screen launcher app: GX design system, big honest status
widgets (server health, camera, assistant), GX6 apps front and
centre, no ads, no tracking, no "news feed" nobody asked for.
A launcher is installable on any Android phone today, no unlock, no
risk. Honest limit: a launcher changes the home screen, not the
system — settings, notifications shade and OEM bloat underneath stay
the manufacturer's.

### Step 2 — GX6 OS: custom ROM based on AOSP/LineageOS

A full GX6 system image: launcher built in, GX6 apps preinstalled,
camera layer in the system camera, GX6 ID in first-run setup, no
bloatware, updates signed by GeniusX6. Built on AOSP/LineageOS
because writing an OS from scratch is not a plan, it's a fantasy.

**The honest limits, stated before anyone flashes anything:**

- **Banking and payment apps may refuse to run.** Play Integrity /
  hardware attestation checks fail on most custom ROMs with unlocked
  bootloaders. Some banks work, some don't, and it can change without
  notice. If your banking app is non-negotiable, GX6 OS may not be
  for your main phone.
- **Play Protect / Google services:** without Google certification,
  Play Protect warnings and missing Play services are expected;
  microG-style compatibility is partial, not magic.
- **Widevine:** DRM level typically drops to L3 on custom ROMs, so
  Netflix/Disney+ etc. may cap at SD quality. The hardware keys for
  L1 do not survive unlocking on most devices.
- **Device support will be narrow.** Each phone needs its own build,
  kernel and proprietary camera/modem blobs. Realistically: a small
  set of well-supported devices (Pixel-class hardware first), not
  "every Android phone". Camera quality on a ROM depends on those
  vendor blobs — the GX6 colour layer helps, it cannot replace a
  missing camera HAL.
- **Security patches are a treadmill.** A ROM is a promise to ship
  monthly patches and OTA updates, signed and tested, forever. GX6 OS
  ships only when that pipeline is real; an unpatched "private" ROM
  is less safe than a patched stock phone, and we will say so.
- **Unlocking wipes the phone and may void warranty**, and some
  carriers/OEMs block unlocking entirely. Those phones get the
  launcher, not the ROM.

No dates are promised for GX6 OS. The launcher is the deliverable
that helps everyone; the ROM is for people who understand the trade
above and still want it.

## 8. Free and unlimited — how

GX6 apps are free and unlimited: no ads, no tracking, no
subscriptions, no feature locks, MIT-licensed where published. The
running costs are deliberately near zero because there is no GX6
cloud to pay for — your devices and, optionally, your own server do
the work. That is not a growth hack; it is the architecture. Software
that does not need a server does not need to monetise you to pay for
one.

---

**Credit: GeniusX6 (Adhip Pandey).** Lens GX6, the Lens GX6era Layer
SDK and this ecosystem design are his work. Free and unlimited.

// Lens GX6 — USB webcam (UVC gadget) detection, honestly.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
//
// The truth about phone-as-webcam over USB: presenting the phone to a
// PC as a standard UVC camera is a SYSTEM function (Android 14 QPR1+
// DeviceAsWebcam service + USB gadget HAL + kernel UVC driver). No
// normal third-party app can switch the USB function or feed the UVC
// gadget — SELinux reserves /dev/video* for the system service, and
// switching functions needs the privileged MANAGE_USB permission.
// What Lens GX6 CAN do: detect whether this phone's maker enabled it
// (ro.usb.uvc.enabled / DeviceAsWebcam service present), watch the USB
// state live, release the camera when webcam mode starts, and walk the
// user through the exact taps. On a Galaxy S26 (One UI 8.5+) that is:
// plug in USB-C → tap the USB notification → choose "Webcam" → Windows
// sees a native UVC camera with its inbox driver, nothing to install
// on the PC. Video only — the PC microphone handles audio.
package com.geniusx6.gx6cam.camera

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** What we could detect about this phone's USB webcam support. */
data class UsbWebcamStatus(
    val androidOk: Boolean,          // Android 14+ (API 34+)
    val uvcProperty: Boolean?,       // ro.usb.uvc.enabled, null = unreadable
    val servicePresent: Boolean,     // DeviceAsWebcam system service found
    val usbConnected: Boolean = false,
    val uvcActive: Boolean = false   // USB function currently = webcam
) {
    /** Maker enabled native USB webcam on this build. */
    val supported: Boolean
        get() = androidOk && (uvcProperty == true || servicePresent)

    val headline: String
        get() = when {
            uvcActive -> "Webcam mode ON — your PC sees this phone as a USB camera"
            supported -> "This phone supports native USB webcam"
            !androidOk -> "Needs Android 14 or newer for native USB webcam"
            else -> "Maker has not enabled USB webcam on this phone"
        }

    val detail: String
        get() = when {
            uvcActive ->
                "Pick the phone (may show as \"UVC\" or the phone name) as the " +
                    "camera in Zoom / Teams / Meet / OBS. Video only — use " +
                    "the PC microphone for audio. Unplug or switch the USB " +
                    "option back to end webcam mode."
            supported ->
                "No app to install on the PC: Windows uses its built-in " +
                    "UVC driver. Up to 1080p60 on Windows, 720p30 on Mac " +
                    "(Galaxy S26 / One UI 8.5 figures; the PC app picks " +
                    "the actual resolution and frame rate)."
            !androidOk ->
                "Native USB webcam (DeviceAsWebcam) arrived in Android 14 " +
                    "QPR1. This phone is on Android ${Build.VERSION.RELEASE}. " +
                    "A system update is the only fix — no app can add it."
            else ->
                "The hardware may be capable, but the maker did not enable " +
                    "ro.usb.uvc.enabled / the DeviceAsWebcam service in this " +
                    "build, so no \"Webcam\" USB option exists. Only a " +
                    "system update (or root / custom ROM) can add it — a " +
                    "normal app cannot switch the USB function."
        }
}

object UsbWebcam {

    /** Exact taps, Galaxy wording first, then stock Android. */
    val steps: List<String> = listOf(
        "Plug the phone into the PC with a USB-C data cable (charge-only cables won't work). Unlock the phone.",
        "Swipe down and tap the USB notification (\"Tap for other USB options\").",
        "Choose \"Webcam\".",
        "On the PC, open Camera / Zoom / Teams / Meet and pick the phone (may show as \"UVC\") as the camera. Nothing to install — Windows' built-in driver handles it.",
        "Optional: tap the \"preview and configure webcam output\" notification on the phone to switch front/rear, 0.6x/1x/2x zoom and the HD quality toggle.",
        "Audio: webcam mode is video only — use the PC microphone."
    )

    private val servicePackages = listOf(
        "com.android.deviceaswebcam",
        "com.android.DeviceAsWebcam",
        "com.samsung.android.deviceaswebcam",
        "com.samsung.android.DeviceAsWebcam"
    )

    fun probe(context: Context, usbConnected: Boolean = false, uvcActive: Boolean = false): UsbWebcamStatus =
        UsbWebcamStatus(
            androidOk = Build.VERSION.SDK_INT >= 34,
            uvcProperty = readUvcProperty(),
            servicePresent = servicePackages.any { pkg ->
                try {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0)
                    true
                } catch (_: PackageManager.NameNotFoundException) { false }
                  catch (_: Exception) { false }
            },
            usbConnected = usbConnected,
            uvcActive = uvcActive
        )

    /** ro.usb.uvc.enabled via hidden SystemProperties; null if unreadable. */
    private fun readUvcProperty(): Boolean? = try {
        val clazz = Class.forName("android.os.SystemProperties")
        val get = clazz.getMethod("get", String::class.java, String::class.java)
        when ((get.invoke(null, "ro.usb.uvc.enabled", "") as? String)?.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
    } catch (_: Exception) { null }

    /** Pure verdict helper (unit-tested). */
    fun verdict(androidApi: Int, uvcProperty: Boolean?, servicePresent: Boolean): String =
        UsbWebcamStatus(androidApi >= 34, uvcProperty, servicePresent).headline
}

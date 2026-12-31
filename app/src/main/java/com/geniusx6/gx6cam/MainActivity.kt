// Lens GX6 — full-quality native camera. Shoot at the sensor's best, then
// share the original file to any app (TikTok / Instagram / Shorts / …) so
// the only compression is the one that app does on upload.
// Native Kotlin + Camera2, no third-party app libraries. No accounts, no ads, no limits.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
//
// Honest mode notes (also shown in-app):
//  • Portrait = Natural colour profile + centre 4:5 crop guide/crop.
//    No synthetic background blur is promised or faked.
//  • Night = longer exposure + capped ISO on phones that expose manual
//    sensor control; otherwise auto-exposure + high-quality noise reduction.
//  • Colour profiles apply to preview + photos. Video records native
//    colour (MediaRecorder has no colour-matrix stage without a GL pipe).
//  • v1.5 professional polish: GX design system tokens, consistent
//    bars/cards/buttons/type/spacing, loading/empty/error states,
//    System/Dark/Light appearance for sheets (viewfinder stays
//    dark-first), 48dp targets + screen-reader labels, one-time
//    dismissible tips, subtle motion (reduce-motion respected).
//    Camera, updater and privacy behaviour are unchanged.
//  • v1.4 in-app updater: checks GitHub Releases in the background
//    (throttled, never while recording) and can download + hand an
//    update to Android's installer. Internet is used only for that
//    check/download — no tracking, no analytics, no accounts, and
//    photos never leave the phone unless the user shares them.
package com.geniusx6.gx6cam

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.IntentFilter
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.util.Size
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.geniusx6.gx6cam.camera.CameraCaps
import com.geniusx6.gx6cam.camera.DeviceInfo
import com.geniusx6.gx6cam.camera.LensOption
import com.geniusx6.gx6cam.camera.LensScanner
import com.geniusx6.gx6cam.camera.PhotoSizeOption
import com.geniusx6.gx6cam.camera.PhotoSizes
import com.geniusx6.gx6cam.camera.DeviceRecommendation
import com.geniusx6.gx6cam.camera.Recommendation
import com.geniusx6.gx6cam.camera.UsbWebcam
import com.geniusx6.gx6cam.camera.UsbWebcamStatus
import com.geniusx6.gx6cam.colour.ColourProfiles
import com.geniusx6.gx6cam.update.ApkProvider
import com.geniusx6.gx6cam.update.Changelog
import com.geniusx6.gx6cam.update.ReleaseInfo
import com.geniusx6.gx6cam.update.UpdateCheck
import com.geniusx6.gx6cam.update.UpdateLogic
import com.geniusx6.gx6cam.update.Updater
import com.geniusx6.gx6cam.ui.CameraOverlayView
import com.geniusx6.gx6cam.ui.Gx
import com.geniusx6.gx6cam.ui.Tips
import com.geniusx6.gx6cam.ui.animateIn
import com.geniusx6.gx6cam.ui.animateOutGone
import com.geniusx6.gx6cam.ui.card
import com.geniusx6.gx6cam.ui.chip
import com.geniusx6.gx6cam.ui.dp
import com.geniusx6.gx6cam.ui.dragHandle
import com.geniusx6.gx6cam.ui.label
import com.geniusx6.gx6cam.ui.pressFeedback
import com.geniusx6.gx6cam.ui.primaryButton
import com.geniusx6.gx6cam.ui.rounded
import com.geniusx6.gx6cam.ui.secondaryButton
import com.geniusx6.gx6cam.ui.sectionLabel
import com.geniusx6.gx6cam.ui.setChipState
import com.geniusx6.gx6cam.ui.stateCard
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity(), TextureView.SurfaceTextureListener {

    private enum class Mode { SLOMO, VIDEO, PHOTO, PORTRAIT, NIGHT, WEBCAM }
    private enum class FlashMode { OFF, AUTO, ON }

    // ---- settings (persisted) ----
    private val prefs by lazy { getSharedPreferences("gx6cam", MODE_PRIVATE) }
    private var profile: ColourProfiles.Profile = ColourProfiles.Profile.NATURAL
    private var jpegQuality = 100
    private var videoQuality = "4k_max"   // 4k_max | 4k | 1080
    private var gridOn = false
    private var wbLocked = false
    private var flashMode = FlashMode.OFF
    private var hdrOn = true
    private var photoAspect = PhotoSizes.Aspect.FULL
    /** Sheet/card appearance: system | dark | light (viewfinder dark-first). */
    private var appearance = "system"
    private var photoSizeChoice: PhotoSizeOption? = null

    // ---- UI ----
    private lateinit var textureView: TextureView
    private lateinit var overlay: CameraOverlayView
    private lateinit var statusPill: TextView
    private lateinit var zoomPill: TextView
    private lateinit var flashIcon: TextView
    private lateinit var hdrIcon: TextView
    private lateinit var gridIcon: TextView
    private lateinit var profileIcon: TextView
    private var evSlider: SeekBar? = null
    private var evValue: TextView? = null
    private lateinit var galleryThumb: ImageView
    private lateinit var galleryEmpty: TextView
    private lateinit var shutterButton: FrameLayout
    private lateinit var tipCard: FrameLayout
    private lateinit var tipContent: LinearLayout
    private lateinit var cameraStateCard: FrameLayout
    private lateinit var cameraStateContent: LinearLayout
    private lateinit var loadingPill: LinearLayout
    /** Tips put off with "Show next time" — this launch only. */
    private val deferredTips = mutableSetOf<String>()
    private var tipShownThisLaunch = false
    private lateinit var shutterInner: View
    private lateinit var lensRow: LinearLayout
    private lateinit var modeScroll: HorizontalScrollView
    private val lensPills = mutableMapOf<String, TextView>()
    private lateinit var mpBar: LinearLayout
    private lateinit var recCard: FrameLayout
    private lateinit var recContent: LinearLayout
    private lateinit var webcamSheet: FrameLayout
    private lateinit var webcamContent: LinearLayout
    private var usbConnected = false
    private var uvcActive = false
    private lateinit var settingsSheet: FrameLayout
    private lateinit var settingsContent: LinearLayout
    private lateinit var permissionOverlay: FrameLayout
    private lateinit var whiteFlash: View
    private val modeLabels = mutableMapOf<Mode, TextView>()

    // ---- camera state ----
    private val cameraManager by lazy { getSystemService(CAMERA_SERVICE) as CameraManager }
    private var allCaps: List<CameraCaps> = emptyList()
    private var caps: CameraCaps? = null
    private var useFront = false
    private var lensOptions: List<LensOption> = emptyList()
    /** Pill key of the selected lens (physical id, or host@ratio zoom stop). */
    private var selectedLensId: String? = null
    /** CONTROL_ZOOM_RATIO for the selected lens on the opened camera
     *  (0.6 / 1 / 3 / 5 …). Hidden Samsung physical lenses are reached
     *  this way on the logical main camera — never opened directly. */
    private var lensZoomRatio = 1f
    /** Camera IDs that failed to open once: never try them again,
     *  route those lenses through zoom instead (no error shown). */
    private val failedOpenIds = mutableSetOf<String>()
    private var mode = Mode.PHOTO
    private var cameraDevice: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recorderFile: File? = null
    private var recording = false
    private var recordStartedAt = 0L
    private var opening = false
    private var retryLowPreview = false
    private var previewSize: Size? = null
    private var jpegSize: Size? = null
    private var videoSize: Size? = null
    private var zoom = 1f
    private var evSteps = 0
    private var afRegions: Array<MeteringRectangle>? = null
    private var aeRegions: Array<MeteringRectangle>? = null
    private var deviceOrientationDeg = 0
    private var lastCapture: File? = null
    private var previewSurface: Surface? = null
    private var preparedOrientation = -1

    // Metadata captured at shutter time (the file arrives asynchronously).
    private var pendingMode = Mode.PHOTO
    private var pendingOrientation = 90
    private var pendingFront = false
    private var pendingProfile: ColourProfiles.Profile = ColourProfiles.Profile.NATURAL

    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var zoomUpdatePending = false

    // ---- in-app updater (v1.4) ----
    // Separate thread so a slow check/download can never touch the
    // camera preview, capture or video paths.
    private val updateIo = Executors.newSingleThreadExecutor()
    private var updateBusy = false            // check or download running
    private var updateDialogShowing = false
    private var pendingUpdatePrompt: ReleaseInfo? = null // found while busy shooting
    private var pendingInstallFile: File? = null          // downloaded, awaiting permission
    private var awaitingInstallPermission = false
    @Volatile private var downloadCancelled = false
    private var updateStatusText = ""
    private var updateStatusView: TextView? = null
    private var updateCheckChip: TextView? = null

    private val orientationListener by lazy {
        object : OrientationEventListener(this) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                deviceOrientationDeg = when {
                    orientation >= 315 || orientation < 45 -> 0
                    orientation < 135 -> 90
                    orientation < 225 -> 180
                    else -> 270
                }
            }
        }
    }

    private val recordTimer = object : Runnable {
        override fun run() {
            if (!recording) return
            val s = ((System.currentTimeMillis() - recordStartedAt) / 1000).toInt()
            showStatus(String.format(Locale.US, "● REC  %d:%02d", s / 60, s % 60), 0)
            mainHandler.postDelayed(this, 500)
        }
    }

    // ------------------------------------------------------------------ life
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadPrefs()
        // GX design system palette before any view exists. The
        // viewfinder HUD stays dark glass over the preview in both
        // appearances; sheets/cards/dialogs follow this choice.
        Gx.applyPalette(Gx.resolveLight(appearance, resources.configuration.uiMode))
        savedInstanceState?.getStringArrayList("deferredTips")
            ?.let { deferredTips += it }
        tipShownThisLaunch =
            savedInstanceState?.getBoolean("tipShownThisLaunch", false) ?: false
        buildUi()
        refreshGalleryStrip()
        if (!hasCameraPermission()) {
            permissionOverlay.visibility = View.VISIBLE
            requestPermissions()
        }
        // v1.4 updater: background GitHub check well after the
        // viewfinder is up. Throttled to once per 6 hours, silent
        // unless an update exists, never blocks preview/capture.
        if (BuildConfig.SELF_UPDATE_ENABLED) {
            mainHandler.postDelayed({ backgroundUpdateCheck() }, 4_000)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("deferredTips", ArrayList(deferredTips))
        outState.putBoolean("tipShownThisLaunch", tipShownThisLaunch)
    }

    override fun onResume() {
        super.onResume()
        // Back from Android Settings after allowing installs: finish
        // the update already downloaded, no re-download needed.
        if (awaitingInstallPermission) {
            awaitingInstallPermission = false
            val file = pendingInstallFile
            if (file != null && canInstallPackages()) {
                pendingInstallFile = null
                mainHandler.postDelayed({ launchInstaller(file) }, 400)
            } else {
                setUpdateStatus(
                    "Update downloaded, but Android still needs your OK " +
                        "to let Lens GX6 install it. Tap \u201cCheck for " +
                        "updates\u201d in Settings and try again when ready."
                )
                toast("Install not allowed yet, so the update was not installed.")
            }
        } else if (pendingUpdatePrompt != null && !recording &&
            ::permissionOverlay.isInitialized &&
            permissionOverlay.visibility != View.VISIBLE
        ) {
            val release = pendingUpdatePrompt
            pendingUpdatePrompt = null
            if (release != null) mainHandler.postDelayed({ showUpdatePrompt(release) }, 600)
        }
        registerUsbReceiver()
        startBgThread()
        if (orientationListener.canDetectOrientation()) orientationListener.enable()
        if (hasCameraPermission()) {
            permissionOverlay.visibility = View.GONE
            if (textureView.isAvailable) openCamera()
        } else {
            permissionOverlay.visibility = View.VISIBLE
        }
    }

    override fun onPause() {
        unregisterUsbReceiver()
        if (recording) stopRecording(restart = false)
        closeCamera()
        stopBgThread()
        orientationListener.disable()
        super.onPause()
    }

    override fun onDestroy() {
        downloadCancelled = true
        updateIo.shutdownNow()
        super.onDestroy()
    }

    private fun loadPrefs() {
        profile = try {
            ColourProfiles.Profile.valueOf(prefs.getString("profile", "NATURAL") ?: "NATURAL")
        } catch (_: Exception) { ColourProfiles.Profile.NATURAL }
        jpegQuality = prefs.getInt("jpegQuality", 100)
        videoQuality = prefs.getString("videoQuality", "4k_max") ?: "4k_max"
        gridOn = prefs.getBoolean("grid", false)
        wbLocked = prefs.getBoolean("wbLock", false)
        hdrOn = prefs.getBoolean("hdr", true)
        flashMode = try {
            FlashMode.valueOf(prefs.getString("flash", "OFF") ?: "OFF")
        } catch (_: Exception) { FlashMode.OFF }
        photoAspect = try {
            PhotoSizes.Aspect.valueOf(prefs.getString("photoAspect", "FULL") ?: "FULL")
        } catch (_: Exception) { PhotoSizes.Aspect.FULL }
        appearance = prefs.getString("appearance", "system") ?: "system"
    }

    private fun savePrefs() {
        prefs.edit()
            .putString("profile", profile.name)
            .putInt("jpegQuality", jpegQuality)
            .putString("videoQuality", videoQuality)
            .putBoolean("grid", gridOn)
            .putBoolean("wbLock", wbLocked)
            .putString("flash", flashMode.name)
            .putBoolean("hdr", hdrOn)
            .putString("photoAspect", photoAspect.name)
            .putString("appearance", appearance)
            .apply()
    }

    // -------------------------------------------------------------------- UI
    // Clean, minimal viewfinder (original GX6 design): slim icon bar on
    // top, lens pills + mode carousel + big shutter at the bottom,
    // everything else lives in the settings sheet. Nothing covers the
    // scene except translucent black bars.
    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) } // video letterbox black

        textureView = TextureView(this).apply { surfaceTextureListener = this@MainActivity }
        root.addView(textureView, FrameLayout.LayoutParams(-1, -1))

        overlay = CameraOverlayView(this).apply { showGrid = gridOn }
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        attachTouch(overlay)

        whiteFlash = View(this).apply {
            setBackgroundColor(0xFFFFFFFF.toInt()); alpha = 0f; isClickable = false
        }
        root.addView(whiteFlash, FrameLayout.LayoutParams(-1, -1))

        root.addView(buildTopBar(), FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.TOP
        })

        // Megapixel selector at the TOP (200M 50M 24M 12M — real
        // supported sizes only, selected highlighted, tap to switch).
        mpBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = rounded(Gx.Color.glass, Gx.Radius.pill, Gx.Color.hudStroke)
            setPadding(dp(Gx.Space.sm), dp(Gx.Space.xs), dp(Gx.Space.sm), dp(Gx.Space.xs))
            visibility = View.GONE
        }
        root.addView(mpBar, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; topMargin = dp(72)
        })

        statusPill = label("", Gx.Type.bodySmall, Gx.Color.hudText, bold = true).apply {
            background = rounded(Gx.Color.glass, Gx.Radius.pill, Gx.Color.hudStroke)
            setPadding(dp(Gx.Space.lg), dp(Gx.Space.sm), dp(Gx.Space.lg), dp(Gx.Space.sm))
            minHeight = dp(36)
            gravity = Gravity.CENTER
            // Screen readers hear mode/recording/status changes.
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.GONE
        }
        root.addView(statusPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; topMargin = dp(128)
        })

        zoomPill = label("1.0×", Gx.Type.bodySmall, Gx.Color.hudText, bold = true).apply {
            background = rounded(Gx.Color.glass, Gx.Radius.pill, Gx.Color.hudStroke)
            setPadding(dp(Gx.Space.md), dp(Gx.Space.sm), dp(Gx.Space.md), dp(Gx.Space.sm))
            minHeight = dp(36); gravity = Gravity.CENTER
            visibility = View.GONE
        }
        root.addView(zoomPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; bottomMargin = dp(196)
        })

        root.addView(buildBottomBar(), FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
        })

        recCard = buildRecommendationCard()
        root.addView(recCard, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(Gx.Space.md); rightMargin = dp(Gx.Space.md); bottomMargin = dp(212)
        })

        // Loading state: spinner + plain words while the camera opens
        // (GX §9 — never a spinner with no words).
        loadingPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(Gx.Color.glass, Gx.Radius.pill, Gx.Color.hudStroke)
            setPadding(dp(Gx.Space.lg), dp(Gx.Space.sm), dp(Gx.Space.lg), dp(Gx.Space.sm))
            visibility = View.GONE
            addView(ProgressBar(this@MainActivity).apply {
                indeterminateTintList = ColorStateList.valueOf(Gx.Color.brandGreen)
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            })
            addView(label("Opening camera…", Gx.Type.bodySmall, Gx.Color.hudText,
                bold = true).apply { setPadding(dp(Gx.Space.sm), 0, 0, 0) })
        }
        root.addView(loadingPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER
        })

        // Error state card (camera busy / not found / session failed)
        // with a Retry action — plain English, never a raw error code.
        cameraStateCard = FrameLayout(this).apply { visibility = View.GONE }
        cameraStateContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cameraStateCard.addView(cameraStateContent, FrameLayout.LayoutParams(-1, -2))
        root.addView(cameraStateCard, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(Gx.Space.md); rightMargin = dp(Gx.Space.md)
            bottomMargin = dp(212)
        })

        // One-time tip card (Got it / Show next time), above bottom bar.
        tipCard = FrameLayout(this).apply { visibility = View.GONE }
        tipContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Gx.Color.glassPanel, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(Gx.Space.xl), dp(Gx.Space.lg), dp(Gx.Space.xl), dp(Gx.Space.lg))
            isClickable = true
        }
        tipCard.addView(tipContent, FrameLayout.LayoutParams(-1, -2))
        root.addView(tipCard, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(Gx.Space.md); rightMargin = dp(Gx.Space.md)
            bottomMargin = dp(212)
        })

        webcamSheet = buildWebcamSheet()
        root.addView(webcamSheet, FrameLayout.LayoutParams(-1, -1))

        settingsSheet = buildSettingsSheet()
        root.addView(settingsSheet, FrameLayout.LayoutParams(-1, -1))

        permissionOverlay = buildPermissionOverlay()
        root.addView(permissionOverlay, FrameLayout.LayoutParams(-1, -1))

        setContentView(root)
        applyPreviewProfile()
        refreshModeUi()
        refreshTopIcons()
    }

    /** Small circular top-bar icon; active = GX green, inactive = dim white. */
    private fun topIcon(glyph: String, desc: String, onClick: () -> Unit): TextView =
        label(glyph, Gx.Type.body, Gx.Color.hudText, bold = true).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x590D1219)
                setStroke(dp(1), Gx.Color.hudStroke)
            }
            // 48dp touch target (GX §11), 24dp-class glyph inside.
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            gravity = Gravity.CENTER
            isClickable = true; isFocusable = true
            contentDescription = desc
            setOnClickListener { onClick() }
            pressFeedback()
        }

    private fun styleTopIcon(icon: TextView, active: Boolean, activeColor: Int = Gx.Color.brandGreen) {
        icon.setTextColor(if (active) activeColor else Gx.Color.hudTextDim)
        icon.isSelected = active
    }

    private fun buildTopBar(): LinearLayout {
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0x990D1219.toInt()) // surface-1 glass
            setPadding(dp(Gx.Space.md), dp(Gx.Space.sm), dp(Gx.Space.md), dp(Gx.Space.sm))
        }
        flashIcon = topIcon("⚡", "Flash") { cycleFlash() }
        hdrIcon = topIcon("HDR", "HDR") { toggleHdr() }.apply { textSize = Gx.Type.caption }
        gridIcon = topIcon("▦", "Grid") {
            gridOn = !gridOn; overlay.showGrid = gridOn; savePrefs(); refreshTopIcons()
        }
        profileIcon = topIcon("◐", "Colour profile") { cycleProfile() }
        top.addView(flashIcon); top.addView(spacer(dp(Gx.Space.sm)))
        top.addView(hdrIcon); top.addView(spacer(dp(Gx.Space.sm)))
        top.addView(gridIcon); top.addView(spacer(dp(Gx.Space.sm)))
        top.addView(profileIcon)
        top.addView(spacer(0, weight = 1f))
        // Tiny brand mark — the only branding in the viewfinder.
        top.addView(label("GX", Gx.Type.bodySmall, Gx.Color.danger, bold = true))
        top.addView(label("6", Gx.Type.bodySmall, Gx.Color.brandGreen, bold = true))
        top.addView(spacer(dp(Gx.Space.md)))
        top.addView(topIcon("⚙", "Settings") { openSettings() })
        return top
    }

    private fun refreshTopIcons() {
        if (!::flashIcon.isInitialized) return
        flashIcon.text = when (flashMode) {
            FlashMode.OFF -> "⚡̸"; FlashMode.AUTO -> "⚡A"; FlashMode.ON -> "⚡"
        }
        styleTopIcon(flashIcon, flashMode != FlashMode.OFF, 0xFFFACC15.toInt())
        flashIcon.contentDescription = flashLabel()
        styleTopIcon(hdrIcon, hdrOn)
        hdrIcon.contentDescription = if (hdrOn) "HDR on" else "HDR off"
        styleTopIcon(gridIcon, gridOn)
        gridIcon.contentDescription = if (gridOn) "Grid on" else "Grid off"
        styleTopIcon(profileIcon, effectiveProfile() != ColourProfiles.Profile.NATIVE)
        profileIcon.contentDescription = "Colour profile: ${profileLabel()}"
    }

    private fun toggleHdr() {
        hdrOn = !hdrOn; savePrefs(); refreshTopIcons(); updatePreview()
        showStatus(when {
            !hdrOn -> "HDR off"
            caps?.hdrScene == true -> "HDR on"
            else -> "HDR on — this lens reports no HDR scene, tone profile still applies"
        })
    }

    private fun cycleProfile() {
        profile = when (profile) {
            ColourProfiles.Profile.NATURAL -> ColourProfiles.Profile.VIVID
            ColourProfiles.Profile.VIVID -> ColourProfiles.Profile.NATIVE
            ColourProfiles.Profile.NATIVE -> ColourProfiles.Profile.NATURAL
        }
        savePrefs(); applyPreviewProfile(); refreshTopIcons()
        showStatus("Colour: ${profileLabel()}" +
            if (mode == Mode.PORTRAIT) " (Portrait shoots Natural)" else "")
    }

    private fun buildBottomBar(): LinearLayout {
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xE60D1219.toInt()) // surface-1 glass
            setPadding(0, dp(Gx.Space.sm), 0, dp(Gx.Space.lg))
        }

        // Lens pill bar (.6  1x  2  3  5  10) — one clean dark pill,
        // active lens highlighted. Hidden physical lenses are reached
        // by zoom ratio on the logical camera, never opened directly.
        lensRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = rounded(0xFF1A2230.toInt(), Gx.Radius.pill, Gx.Color.hudStroke)
            setPadding(dp(Gx.Space.xs), dp(Gx.Space.xs), dp(Gx.Space.xs), dp(Gx.Space.xs))
        }
        val lensWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(Gx.Space.xs), 0, dp(Gx.Space.xs))
            addView(lensRow)
        }
        bottom.addView(lensWrap)

        // Mode carousel: SLO-MO · VIDEO · PHOTO · PORTRAIT · NIGHT
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(90), 0, dp(90), 0)
        }
        for (m in Mode.values()) {
            val tv = label(modeTitle(m), Gx.Type.bodySmall, Gx.Color.hudTextDim,
                bold = false).apply {
                letterSpacing = 0.08f
                setPadding(dp(Gx.Space.lg), dp(Gx.Space.md), dp(Gx.Space.lg), dp(Gx.Space.md))
                minHeight = dp(48)
                gravity = Gravity.CENTER
                isClickable = true; isFocusable = true
                contentDescription = modeTitle(m) + " mode"
                setOnClickListener { selectMode(m) }
                pressFeedback()
            }
            modeLabels[m] = tv
            modeRow.addView(tv)
        }
        modeScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(modeRow)
        }
        bottom.addView(modeScroll, LinearLayout.LayoutParams(-1, -2))

        // Gallery thumbnail | big shutter | flip.
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(Gx.Space.xxl), dp(Gx.Space.sm), dp(Gx.Space.xxl), 0)
        }
        val left = FrameLayout(this)
        galleryThumb = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(0xFF11161F.toInt(), Gx.Radius.md, 0x66FFFFFF)
            clipToOutline = true
            contentDescription = "No captures yet"
            isClickable = true; isFocusable = true
            setOnClickListener {
                val f = lastCapture
                if (f != null && f.exists()) viewFile(f)
                else showStatus("No captures yet — take a photo first")
            }
            setOnLongClickListener {
                val f = lastCapture
                if (f != null && f.exists()) { shareFile(f); true } else false
            }
            pressFeedback()
        }
        left.addView(galleryThumb, FrameLayout.LayoutParams(dp(52), dp(52)).apply {
            gravity = Gravity.CENTER
        })
        // Empty state glyph until the first capture lands.
        galleryEmpty = label("▦", Gx.Type.bodyLarge, Gx.Color.hudTextDim, bold = true).apply {
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        left.addView(galleryEmpty, FrameLayout.LayoutParams(dp(52), dp(52)).apply {
            gravity = Gravity.CENTER
        })
        controls.addView(left, LinearLayout.LayoutParams(0, -2, 1f))

        shutterButton = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x00000000); setStroke(dp(5), 0xFFFFFFFF.toInt())
            }
            isClickable = true; isFocusable = true
            contentDescription = "Take photo"
            setOnClickListener { onShutter() }
            pressFeedback()
        }
        shutterInner = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFFFFFFFF.toInt())
            }
        }
        shutterButton.addView(shutterInner, FrameLayout.LayoutParams(dp(64), dp(64)).apply {
            gravity = Gravity.CENTER
        })
        controls.addView(shutterButton, LinearLayout.LayoutParams(dp(80), dp(80)))

        val right = FrameLayout(this)
        right.addView(topIcon("⟲", "Flip camera") { switchCamera() }.apply {
            textSize = 19f
            layoutParams = FrameLayout.LayoutParams(dp(48), dp(48)).apply {
                gravity = Gravity.CENTER
            }
        })
        controls.addView(right, LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(controls)
        return bottom
    }

    /** Rebuild the lens pill bar (.6  1x  2  3  5  10) from the scan. */
    private fun refreshLensPills() {
        if (!::lensRow.isInitialized) return
        runOnUiThread {
            lensRow.removeAllViews()
            lensPills.clear()
            if (lensOptions.size <= 1) {
                lensRow.visibility = View.GONE
                return@runOnUiThread
            }
            lensRow.visibility = View.VISIBLE
            lensOptions.forEach { option ->
                val active = option.cameraId == selectedLensId ||
                    (selectedLensId == null && option.isMain)
                val pill = label(
                    if (option.isMain) "1×" else option.label, Gx.Type.bodySmall,
                    if (active) 0xFFFFFFFF.toInt() else 0xD9F2F5F9.toInt(),
                    bold = active
                ).apply {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(if (active) 0xFF334155.toInt() else 0x00000000)
                        if (active) setStroke(dp(1), Gx.Color.brandGreen)
                    }
                    gravity = Gravity.CENTER
                    isClickable = true; isFocusable = true
                    isSelected = active
                    contentDescription = "Lens ${option.label}x" +
                        (if (option.isMain) " main" else "") +
                        if (active) ", selected" else ""
                    setOnClickListener { selectLens(option) }
                    pressFeedback()
                }
                lensPills[option.cameraId] = pill
                // 48dp touch target (GX §11).
                lensRow.addView(pill, LinearLayout.LayoutParams(dp(48), dp(48)))
            }
        }
    }

    private fun selectLens(option: LensOption) {
        if (recording) { showStatus("Stop recording first"); return }
        if (option.cameraId == selectedLensId) {
            // Tapping the active lens resets pinch zoom.
            if (zoom > 1.01f) { zoom = 1f; updatePreview(); showStatus("${option.label}×") }
            return
        }
        selectedLensId = option.cameraId
        lensZoomRatio = option.zoomRatio
        zoom = 1f; afRegions = null; aeRegions = null; retryLowPreview = false
        showStatus("${option.label}×" +
            if (option.equivMm > 0f) " · ${option.equivMm.toInt()}mm" else "")
        refreshLensPills()
        if (option.openCameraId == caps?.cameraId && cameraDevice != null) {
            // Same opened camera (logical main): just change zoom ratio.
            // This is how .6/3/5 work on Samsung — the HAL switches the
            // physical lens itself. No reopen, no error.
            updatePreview()
        } else {
            closeCamera()
            openCamera()
        }
    }

    /** The currently selected lens pill, if any. */
    private fun selectedLens(): LensOption? =
        lensOptions.firstOrNull { it.cameraId == selectedLensId }
            ?: lensOptions.firstOrNull { it.isMain }

    /** Effective zoom on the opened camera: lens ratio × pinch zoom. */
    private fun effectiveZoom(): Float = lensZoomRatio * zoom

    /** Zoom-ratio range the opened camera really reports. */
    private fun zoomRange(): Pair<Float, Float> {
        val c = caps ?: return 1f to 1f
        val lo = if (c.zoomRatioMin > 0f) c.zoomRatioMin else 1f
        val hi = if (c.zoomRatioMax >= lo) c.zoomRatioMax else lo
        return lo to hi
    }

    private fun spacer(widthDp: Int, weight: Float = 0f): View =
        View(this).apply {
            layoutParams = if (weight > 0f) LinearLayout.LayoutParams(0, 1, weight)
            else LinearLayout.LayoutParams(dp(widthDp), 1)
        }

    private fun modeTitle(m: Mode): String = when (m) {
        Mode.SLOMO -> "SLO-MO"; Mode.VIDEO -> "VIDEO"; Mode.PHOTO -> "PHOTO"
        Mode.PORTRAIT -> "PORTRAIT"; Mode.NIGHT -> "NIGHT"; Mode.WEBCAM -> "WEBCAM"
    }

    private fun isVideoLike(m: Mode = mode): Boolean = m == Mode.VIDEO || m == Mode.SLOMO
    private fun slomoFps(): Int = (caps?.highSpeedMaxFps ?: 0).coerceIn(0, 240)

    private fun flashLabel(): String = when (flashMode) {
        FlashMode.OFF -> "Flash off"; FlashMode.AUTO -> "Flash auto"; FlashMode.ON -> "Flash on"
    }

    private fun profileLabel(): String = when (effectiveProfile()) {
        ColourProfiles.Profile.NATURAL -> "Natural"
        ColourProfiles.Profile.VIVID -> "Vivid"
        ColourProfiles.Profile.NATIVE -> "Native"
    }

    /** Portrait always shoots Natural, whatever the saved profile is. */
    private fun effectiveProfile(): ColourProfiles.Profile =
        if (mode == Mode.PORTRAIT) ColourProfiles.Profile.NATURAL else profile

    private fun evLabel(): String {
        val step = caps?.aeCompensationStep?.toDouble() ?: (1.0 / 3.0)
        val ev = evSteps * step
        return String.format(Locale.US, "%+.1f", ev)
    }

    // ------------------------------------------------------- settings sheet
    private fun buildSettingsSheet(): FrameLayout {
        val sheet = FrameLayout(this).apply {
            setBackgroundColor(0xB8070A12.toInt()) // gx-black scrim 72%
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideSheet(this) }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Gx.Color.glassPanel, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(Gx.Space.xl), dp(Gx.Space.md), dp(Gx.Space.xl), dp(Gx.Space.xl))
            isClickable = true
        }
        panel.addView(dragHandle())
        val scroll = ScrollView(this)
        settingsContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(settingsContent)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(panel, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(Gx.Space.md); rightMargin = dp(Gx.Space.md)
            bottomMargin = dp(Gx.Space.md)
        })
        return sheet
    }

    private fun openSettings() {
        refreshSettings()
        showSheet(settingsSheet)
    }

    /** Sheet/card entry: fade + 8dp rise (GX §10), reduce-motion safe. */
    private fun showSheet(sheet: View) {
        sheet.animate().cancel()
        sheet.visibility = View.VISIBLE
        sheet.animateIn()
    }

    private fun hideSheet(sheet: View) = sheet.animateOutGone()

    private fun sectionTitle(text: String): TextView = sectionLabel(text)

    /** Wrap rows in a GX card with a top gap — consistent grouping. */
    private fun cardOf(build: LinearLayout.() -> Unit): LinearLayout =
        card().apply {
            build()
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.topMargin = dp(Gx.Space.xs)
            layoutParams = lp
        }

    private fun optionRow(options: List<Pair<String, Boolean>>, onPick: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { i, (text, active) ->
            if (i > 0) row.addView(spacer(dp(8)))
            row.addView(chip(text, active) { onPick(i) }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        return row
    }

    private fun refreshSettings() {
        val c = settingsContent
        c.removeAllViews()
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(label("Lens GX6 settings", Gx.Type.title, Gx.Color.textPrimary,
            bold = true, gravity = Gravity.START).apply {
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        titleCol.addView(label("Version ${currentVersion()} · free, unlimited",
            Gx.Type.caption, Gx.Color.textSecondary, gravity = Gravity.START)
            .apply { setPadding(0, dp(Gx.Space.xs), 0, 0) })
        titleRow.addView(titleCol)
        titleRow.addView(spacer(0, weight = 1f))
        titleRow.addView(secondaryButton("Done") { hideSheet(settingsSheet) })
        c.addView(titleRow)

        c.addView(sectionTitle("RECOMMENDED FOR THIS PHONE"))
        val rec = currentRecommendation()
        c.addView(label(rec.headline, Gx.Type.body, Gx.Color.textPrimary, bold = true,
            gravity = Gravity.START))
        c.addView(label(rec.summary, Gx.Type.body, Gx.Color.success, bold = true,
            gravity = Gravity.START).apply { setPadding(0, dp(4), 0, 0) })
        c.addView(label(rec.detail, Gx.Type.bodySmall, Gx.Color.textSecondary,
            gravity = Gravity.START).apply {
            setPadding(0, dp(6), 0, 0); setLineSpacing(0f, 1.25f)
        })
        val recChoice = prefs.getString("recChoice", null)
        c.addView(primaryButton(
            if (recChoice == "applied") "✓ Recommended applied — tap to re-apply"
            else "Apply Recommended"
        ) { applyRecommendation() }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(Gx.Space.md)
            layoutParams = lp
        })

        c.addView(sectionTitle("THIS PHONE — AUTO-DETECTED"))
        c.addView(label(DeviceInfo.summary(this, caps), Gx.Type.bodySmall, Gx.Color.textSecondary,
            gravity = Gravity.START).apply { setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("LENSES ON THIS PHONE — TAP TO SWITCH"))
        if (lensOptions.isEmpty()) {
            c.addView(stateCard("◎", "Scanning lenses…",
                "Lens GX6 is checking every real lens on this phone. " +
                    "This takes a moment after opening the app.",
                loading = true))
        } else {
            for (option in lensOptions) {
                val active = option.cameraId == selectedLensId
                val name = when {
                    option.isMain -> "Main lens (best — default)"
                    option.ratio < 0.85f -> "Ultra-wide"
                    option.ratio < 1.8f -> "Wide"
                    else -> "Telephoto"
                }
                val detail = "${option.label}× · $name" +
                    (if (option.equivMm > 0f) " · ${option.equivMm.toInt()}mm" else "") +
                    (if (option.candidate.jpegMp > 0f)
                        " · ${option.candidate.jpegMp.toInt()} MP" else "") +
                    (if (option.viaZoom) " · via main camera zoom" else "") +
                    (if (active) "  ● in use" else "")
                c.addView(chip(detail, active) {
                    hideSheet(settingsSheet)
                    selectLens(option)
                }.apply {
                    gravity = Gravity.START
                    val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(6)
                    layoutParams = lp
                })
            }
            c.addView(label(
                "Lens GX6 scans every real lens and starts on the best main " +
                    "lens. Pills (.6 1x 2 3 5 10) switch instantly — lenses " +
                    "the phone hides behind the main camera are reached by " +
                    "zoom ratio, never opened directly.",
                Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })
        }

        c.addView(sectionTitle("CONTROLS"))
        val controlRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controlRow.addView(chip("HDR", hdrOn) { toggleHdr(); refreshSettings() },
            LinearLayout.LayoutParams(0, -2, 1f))
        controlRow.addView(spacer(dp(8)))
        controlRow.addView(chip("Grid", gridOn) {
            gridOn = !gridOn; overlay.showGrid = gridOn; savePrefs()
            refreshTopIcons(); refreshSettings()
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controlRow.addView(spacer(dp(8)))
        controlRow.addView(chip("WB Lock", wbLocked) {
            wbLocked = !wbLocked; savePrefs(); updatePreview(); refreshSettings()
            showStatus(if (wbLocked) "White balance locked" else "White balance auto")
        }, LinearLayout.LayoutParams(0, -2, 1f))
        c.addView(controlRow)

        val evRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        evRow.addView(label("EV", Gx.Type.caption, Gx.Color.textSecondary, bold = true))
        val range = caps?.aeCompensationRange
        evSlider = SeekBar(this).apply {
            max = if (range != null) max(range.upper - range.lower, 1) else 12
            progress = if (range != null) evSteps - range.lower else 6
            progressTintList = ColorStateList.valueOf(Gx.Color.success)
            thumbTintList = ColorStateList.valueOf(Gx.Color.brandRedStrong)
            minHeight = dp(48)
            contentDescription = "Exposure compensation"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val r = caps?.aeCompensationRange ?: return
                    evSteps = (r.lower + p).coerceIn(r.lower, r.upper)
                    evValue?.text = evLabel()
                    updatePreview()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        evRow.addView(evSlider, LinearLayout.LayoutParams(0, -2, 1f))
        evValue = label(evLabel(), Gx.Type.bodySmall, Gx.Color.textSecondary, bold = true)
        evRow.addView(evValue)
        c.addView(evRow)

        val hasCapture = lastCapture?.exists() == true
        c.addView(secondaryButton(
            if (hasCapture) "Share last capture — full quality"
            else "Share last capture — no captures yet"
        ) {
            val f = lastCapture
            if (f != null && f.exists()) shareFile(f)
            else showStatus("No captures yet — take a photo or video first")
        }.apply {
            alpha = if (hasCapture) 1f else 0.55f
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(Gx.Space.md)
            layoutParams = lp
        })
        if (!hasCapture) c.addView(label(
            "Your first photo or video will appear here, ready to " +
                "share as the original full-quality file.",
            Gx.Type.caption, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(Gx.Space.sm), 0, 0); setLineSpacing(0f, 1.3f) })

        c.addView(sectionTitle("PHOTO SIZE — MEGAPIXELS THIS LENS SUPPORTS"))
        val aspects = caps?.let {
            PhotoSizes.availableAspects(
                it.jpegSizes.map { s2 -> s2.width to s2.height },
                it.highResJpegSizes.map { s2 -> s2.width to s2.height })
        } ?: listOf(PhotoSizes.Aspect.FULL)
        if (photoAspect !in aspects) photoAspect = PhotoSizes.Aspect.FULL
        c.addView(optionRow(aspects.map { it.title to (photoAspect == it) }) { i ->
            pickPhotoAspect(aspects[i])
        })
        val sizeOptions = currentPhotoOptions()
        if (sizeOptions.isEmpty()) {
            c.addView(stateCard("◎", "Scanning supported sizes…",
                "Checking the real photo sizes this lens supports, " +
                    "including ultra-high-resolution modes.",
                loading = true).apply {
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.topMargin = dp(Gx.Space.sm); layoutParams = lp
            })
        } else {
            sizeOptions.chunked(3).forEach { chunk ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0)
                }
                chunk.forEachIndexed { i, option ->
                    if (i > 0) row.addView(spacer(dp(8)))
                    val active = photoSizeChoice?.let {
                        it.width == option.width && it.height == option.height
                    } == true
                    row.addView(chip(option.mpLabel, active) { pickPhotoSize(option) },
                        LinearLayout.LayoutParams(0, -2, 1f))
                }
                repeat(3 - chunk.size) {
                    row.addView(spacer(dp(8)))
                    row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
                }
                c.addView(row)
            }
            c.addView(label(
                "Selected: ${photoSizeChoice?.label ?: "—"}" +
                    (if (photoSizeChoice?.highRes == true)
                        " (ultra-high-res sensor mode)" else "") +
                    ". Only real sizes from this lens are listed; the " +
                    "largest is the default best quality. Smaller sizes " +
                    "shoot faster and share quicker.",
                Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })
        }

        c.addView(sectionTitle("USB WEBCAM — PHONE AS PC CAMERA"))
        val ws = webcamStatus()
        c.addView(label(ws.headline, Gx.Type.bodySmall, Gx.Color.textSecondary,
            gravity = Gravity.START).apply { setLineSpacing(0f, 1.3f) })
        c.addView(secondaryButton("Webcam setup + exact steps") {
            hideSheet(settingsSheet)
            selectMode(Mode.WEBCAM)
        }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(8)
            layoutParams = lp
        })

        c.addView(sectionTitle("COLOUR PROFILE  (preview + photos)"))
        val profiles = listOf(
            ColourProfiles.Profile.NATURAL to "Natural",
            ColourProfiles.Profile.VIVID to "Vivid",
            ColourProfiles.Profile.NATIVE to "Native"
        )
        c.addView(optionRow(profiles.map { it.second to (profile == it.first) }) { i ->
            profile = profiles[i].first; savePrefs(); applyPreviewProfile()
            refreshTopIcons()
            refreshSettings()
        })
        c.addView(label(
            "Natural = true-to-life GX6 grade. Vivid = punchier colour. " +
                "Native = untouched sensor JPEG. Portrait always uses Natural. " +
                "Video records native colour.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("PHOTO QUALITY  (JPEG compression)"))
        val qualities = listOf(100 to "Max 100", 95 to "High 95", 88 to "Balanced 88")
        c.addView(optionRow(qualities.map { it.second to (jpegQuality == it.first) }) { i ->
            jpegQuality = qualities[i].first; savePrefs(); refreshSettings()
        })

        c.addView(sectionTitle("VIDEO QUALITY"))
        val vids = listOf(
            "4k_max" to "4K Max", "4k" to "4K", "1080" to "1080p"
        )
        c.addView(optionRow(vids.map { it.second to (videoQuality == it.first) }) { i ->
            videoQuality = vids[i].first; savePrefs(); refreshSettings()
            if (isVideoLike() && !recording) restartSession()
        })
        c.addView(label(
            "4K Max ≈ 45 Mbps where the camera supports 3840×2160; " +
                "smaller cameras use their largest size. Share sends the " +
                "original file — no recompression by Lens GX6.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("HONEST MODES"))
        c.addView(label(
            "Slo-mo: real high-speed capture where the lens supports it " +
                "(120/240 fps), else 60 fps — the app says which.\n" +
                "Portrait: Natural profile + centre 4:5 crop. No fake blur.\n" +
                "Night: longer exposure + capped ISO where the phone allows " +
                "manual sensor control, else auto + HQ noise reduction.\n" +
                "Tap to focus/expose · pinch to zoom · lens pills switch real lenses.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setLineSpacing(0f, 1.3f) })

        c.addView(sectionTitle("APPEARANCE"))
        c.addView(cardOf {
            val options = listOf(
                "system" to "System", "dark" to "Dark", "light" to "Light")
            addView(optionRow(options.map { it.second to (appearance == it.first) }) { i ->
                if (appearance != options[i].first) {
                    appearance = options[i].first
                    savePrefs()
                    showStatus("Appearance: ${options[i].second}")
                    recreate()
                }
            })
            addView(label(
                "Applies to Settings, cards and dialogs. The " +
                    "viewfinder stays dark over the live preview in " +
                    "both appearances, so controls stay readable " +
                    "while you shoot.",
                Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setPadding(0, dp(Gx.Space.sm), 0, 0); setLineSpacing(0f, 1.3f) })
        })

        c.addView(sectionTitle("HELP"))
        c.addView(cardOf {
            addView(label(
                "Quick tips appear once over the viewfinder. " +
                    "\u201cGot it\u201d dismisses a tip for good; " +
                    "\u201cShow next time\u201d brings it back next launch.",
                Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setLineSpacing(0f, 1.3f) })
            addView(secondaryButton("Show tips again") {
                Tips.all.forEach {
                    prefs.edit().remove(Tips.seenKey(it.id)).apply()
                }
                deferredTips.clear()
                tipShownThisLaunch = false
                hideSheet(settingsSheet)
                mainHandler.postDelayed({ maybeShowTip() }, 600)
                showStatus("Tips reset — the first one is on its way")
            }.apply {
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.topMargin = dp(Gx.Space.md); layoutParams = lp
            })
        })

        c.addView(sectionTitle("UPDATES"))
        c.addView(label("Lens GX6 ${currentVersion()}", Gx.Type.body, Gx.Color.textPrimary,
            bold = true, gravity = Gravity.START))
        c.addView(label(
            if (!BuildConfig.SELF_UPDATE_ENABLED)
                "Updates come from F-Droid. This build has no " +
                    "self-updater and no internet permission — Lens GX6 " +
                    "works fully offline. No tracking, no analytics, " +
                    "no accounts — your photos and videos never leave " +
                    "this phone unless you share them."
            else
            "Lens GX6 checks GitHub for a newer version in the " +
                "background (at most once every 6 hours, never while " +
                "you're recording) and only speaks up when one is " +
                "found. Updates download inside the app; Android then " +
                "asks you to tap Install once — sideloaded apps can't " +
                "install silently, and that's a good thing.\n" +
                "Internet is used only for that GitHub update check " +
                "and download. No tracking, no analytics, no " +
                "accounts — your photos and videos never leave this " +
                "phone unless you share them.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(6), 0, 0); setLineSpacing(0f, 1.3f) })
        val status = label(updateStatusText, Gx.Type.bodySmall, Gx.Color.textSecondary,
            gravity = Gravity.START).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(Gx.Space.md), 0, 0)
            visibility = if (updateStatusText.isBlank()) View.GONE else View.VISIBLE
        }
        updateStatusView = status
        c.addView(status)
        val checkChip = primaryButton("Check for updates") {
            manualUpdateCheck()
        }.apply {
            gravity = Gravity.CENTER
            isEnabled = !updateBusy
            alpha = if (updateBusy) 0.5f else 1f
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(Gx.Space.md)
            layoutParams = lp
        }
        updateCheckChip = checkChip
        if (BuildConfig.SELF_UPDATE_ENABLED) c.addView(checkChip)

        c.addView(sectionTitle("WHAT'S NEW"))
        for (entry in Changelog.entries) {
            c.addView(cardOf {
                addView(label(
                    "Lens GX6 ${entry.version} — ${entry.date}",
                    Gx.Type.body, Gx.Color.textPrimary, bold = true,
                    gravity = Gravity.START))
                addView(label(entry.notes, Gx.Type.bodySmall,
                    Gx.Color.textSecondary, gravity = Gravity.START).apply {
                    setPadding(0, dp(Gx.Space.sm), 0, 0); setLineSpacing(0f, 1.3f)
                })
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).topMargin = dp(Gx.Space.sm)
            })
        }

        c.addView(sectionTitle("ABOUT"))
        c.addView(cardOf {
            addView(label("Lens GX6 ${currentVersion()}",
                Gx.Type.bodyLarge, Gx.Color.textPrimary, bold = true,
                gravity = Gravity.START))
            addView(label("Full quality. Share anywhere. · by GeniusX6 (Adhip Pandey)",
                Gx.Type.bodySmall, Gx.Color.success, bold = true,
                gravity = Gravity.START).apply {
                setPadding(0, dp(Gx.Space.xs), 0, dp(Gx.Space.sm)) })
            addView(label(
            "Lens GX6 by GeniusX6 (Adhip Pandey) is an independent, " +
                "unofficial app. It is not affiliated with, endorsed " +
                "by, or sponsored by Apple, Google, Samsung, or any " +
                "other company named in the app or its docs. All " +
                "product and company names are trademarks of their " +
                "respective owners and are used only to describe " +
                "compatibility. Apple and iPhone are trademarks of " +
                "Apple Inc. Android is a trademark of Google LLC. " +
                "Samsung and Galaxy are trademarks of Samsung " +
                "Electronics. Windows is a trademark of Microsoft.\n" +
                "The MIT licence covers the code, not the name: " +
                "\u201cLens GX6\u201d (formerly \u201cGX6 Cam\u201d) and the " +
                "GeniusX6 name identify this " +
                "project and its official releases; forks must not " +
                "present themselves as Lens GX6 or GX6 Cam, or imply " +
                "endorsement " +
                "by GeniusX6 (Adhip Pandey).",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setLineSpacing(0f, 1.3f) })
        })

        c.addView(sectionTitle("OPEN-SOURCE LICENCES"))
        c.addView(cardOf {
            addView(label(
            "Lens GX6 itself is MIT-licensed (see LICENSE in the " +
                "source repo). It bundles the Kotlin standard " +
                "library, Copyright 2010-2024 JetBrains s.r.o and " +
                "respective authors and developers, licensed under " +
                "the Apache License, Version 2.0 " +
                "(apache.org/licenses/LICENSE-2.0). Full third-party " +
                "notices: THIRD-PARTY-LICENSES.md in the source repo. " +
                "No other third-party code is bundled in the app; " +
                "Pillow (HPND licence) is used only as icon " +
                "generation tooling and is not in the APK.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
            ).apply { setLineSpacing(0f, 1.3f) })
        })

        c.addView(label(
            "Lens GX6 ${currentVersion()} by GeniusX6 (Adhip Pandey) — free, unlimited",
            Gx.Type.caption, Gx.Color.textSecondary, bold = true
        ).apply { setPadding(0, dp(Gx.Space.xxl), 0, dp(Gx.Space.sm)) })
    }


    // ------------------------------------------- megapixels + USB webcam
    private fun currentPhotoOptions(): List<PhotoSizeOption> {
        val c = caps ?: return emptyList()
        return PhotoSizes.options(
            c.jpegSizes.map { it.width to it.height },
            c.highResJpegSizes.map { it.width to it.height },
            photoAspect
        )
    }

    /**
     * Top megapixel bar: 200M 50M 24M 12M — only sizes this camera
     * really supports, selected highlighted, tap switches instantly.
     */
    private fun refreshMpBar() {
        if (!::mpBar.isInitialized) return
        runOnUiThread {
            mpBar.removeAllViews()
            val options = currentPhotoOptions()
            val show = options.size > 1 && !isVideoLike() && mode != Mode.WEBCAM
            mpBar.visibility = if (show) View.VISIBLE else View.GONE
            if (!show) return@runOnUiThread
            for (option in options) {
                val active = photoSizeChoice?.let {
                    it.width == option.width && it.height == option.height
                } == true
                val tv = label(option.topLabel, Gx.Type.body,
                    if (active) Gx.Color.brandGreen else 0xE6F2F5F9.toInt(),
                    bold = active
                ).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(Gx.Space.lg), dp(Gx.Space.md), dp(Gx.Space.lg), dp(Gx.Space.md))
                    minWidth = dp(48); minHeight = dp(48)
                    isClickable = true; isFocusable = true
                    isSelected = active
                    contentDescription = "Photo size ${option.mpLabel}" +
                        if (active) ", selected" else ""
                    setOnClickListener { pickPhotoSize(option) }
                    pressFeedback()
                }
                mpBar.addView(tv)
            }
        }
    }

    // ------------------------------------------------- recommendation
    private fun currentRecommendation(): DeviceRecommendation =
        Recommendation.recommend(
            DeviceInfo.deviceLabel(), lensOptions, currentPhotoOptions())

    private fun buildRecommendationCard(): FrameLayout {
        val card = FrameLayout(this).apply { visibility = View.GONE }
        recContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Gx.Color.glassPanel, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(Gx.Space.xl), dp(Gx.Space.lg), dp(Gx.Space.xl), dp(Gx.Space.lg))
            isClickable = true
        }
        card.addView(recContent, FrameLayout.LayoutParams(-1, -2))
        return card
    }

    /** First-launch card: shown once after the scan, choice remembered. */
    private fun maybeShowRecommendation() {
        if (!::recCard.isInitialized) return
        if (prefs.getBoolean("recShown", false)) return
        if (caps == null || lensOptions.isEmpty()) return
        if (permissionOverlay.visibility == View.VISIBLE) return
        runOnUiThread {
            if (prefs.getBoolean("recShown", false)) return@runOnUiThread
            val rec = currentRecommendation()
            val c = recContent
            c.removeAllViews()
            c.addView(label("✦ ${rec.headline}", Gx.Type.bodyLarge, Gx.Color.textPrimary,
                bold = true, gravity = Gravity.START))
            c.addView(label(rec.summary, 15f, Gx.Color.success,
                bold = true, gravity = Gravity.START).apply {
                setPadding(0, dp(6), 0, 0)
            })
            c.addView(label(rec.detail, Gx.Type.bodySmall, Gx.Color.textSecondary,
                gravity = Gravity.START).apply {
                setPadding(0, dp(6), 0, 0); setLineSpacing(0f, 1.3f)
            })
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(Gx.Space.lg), 0, 0)
            }
            row.addView(primaryButton("Apply Recommended") {
                applyRecommendation()
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(spacer(dp(Gx.Space.sm)))
            row.addView(secondaryButton("Keep mine") {
                prefs.edit().putBoolean("recShown", true)
                    .putString("recChoice", "dismissed").apply()
                hideSheet(recCard)
                mainHandler.postDelayed({ maybeShowTip() }, 800)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            c.addView(row)
            showSheet(recCard)
        }
    }

    /** One tap: balanced MP + best main lens 1x + Natural. Remembered. */
    private fun applyRecommendation() {
        val rec = currentRecommendation()
        prefs.edit().putBoolean("recShown", true)
            .putString("recChoice", "applied").apply()
        if (::recCard.isInitialized) hideSheet(recCard)
        mainHandler.postDelayed({ maybeShowTip() }, 1200)
        profile = ColourProfiles.Profile.NATURAL
        savePrefs(); applyPreviewProfile(); refreshTopIcons()
        val main = lensOptions.firstOrNull { it.isMain }
        if (main != null && main.cameraId != selectedLensId) selectLens(main)
        else if (main != null) {
            lensZoomRatio = main.zoomRatio; zoom = 1f; updatePreview()
        }
        val mp = rec.mpOption
        if (mp != null && (photoSizeChoice?.width != mp.width ||
                photoSizeChoice?.height != mp.height)) {
            pickPhotoSize(mp)
        } else {
            refreshMpBar()
        }
        showStatus("Recommended applied · ${rec.summary}", 3600)
        if (::settingsSheet.isInitialized &&
            settingsSheet.visibility == View.VISIBLE) refreshSettings()
    }

    // ------------------------------------------------- tips (v1.5)
    /**
     * One-time tip card: at most one per launch, only over a live
     * viewfinder. "Got it" = never again; "Show next time" = back
     * next launch. Never while recording or over another surface.
     */
    private fun maybeShowTip() {
        if (!::tipCard.isInitialized || tipShownThisLaunch) return
        val tip = Tips.nextTip(
            Tips.seenIds { key -> prefs.getBoolean(key, false) },
            deferredTips
        ) ?: return
        if (recording || cameraDevice == null ||
            permissionOverlay.visibility == View.VISIBLE ||
            settingsSheet.visibility == View.VISIBLE ||
            webcamSheet.visibility == View.VISIBLE ||
            recCard.visibility == View.VISIBLE ||
            !prefs.getBoolean("recShown", false)
        ) {
            // Blocked for now (sheet open, recording…): check again
            // shortly rather than losing this launch's tip.
            mainHandler.postDelayed({ maybeShowTip() }, 6_000)
            return
        }
        runOnUiThread {
            if (tipShownThisLaunch || recording) return@runOnUiThread
            tipShownThisLaunch = true
            val c = tipContent
            c.removeAllViews()
            c.addView(label("TIP", Gx.Type.caption, Gx.Color.success, bold = true,
                gravity = Gravity.START).apply { letterSpacing = 0.08f })
            c.addView(label(tip.title, Gx.Type.bodyLarge, Gx.Color.textPrimary,
                bold = true, gravity = Gravity.START)
                .apply { setPadding(0, dp(Gx.Space.sm), 0, 0) })
            c.addView(label(tip.body, Gx.Type.bodySmall, Gx.Color.textSecondary,
                gravity = Gravity.START).apply {
                setPadding(0, dp(Gx.Space.sm), 0, 0); setLineSpacing(0f, 1.3f)
            })
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(Gx.Space.lg), 0, 0)
            }
            row.addView(primaryButton("Got it") {
                prefs.edit().putBoolean(Tips.seenKey(tip.id), true).apply()
                hideSheet(tipCard)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(spacer(dp(Gx.Space.sm)))
            row.addView(secondaryButton("Show next time") {
                deferredTips += tip.id
                hideSheet(tipCard)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            c.addView(row)
            showSheet(tipCard)
        }
    }

    // ------------------------------------------- camera states (v1.5)
    private fun setCameraLoading(loading: Boolean) {
        if (!::loadingPill.isInitialized) return
        runOnUiThread {
            if (loading) {
                loadingPill.animate().cancel()
                loadingPill.visibility = View.VISIBLE
                loadingPill.animateIn()
            } else loadingPill.animateOutGone()
        }
    }

    /** Error state card with Retry — what broke + what to do (GX §9). */
    private fun showCameraError(title: String, body: String) {
        if (!::cameraStateCard.isInitialized) return
        runOnUiThread {
            setCameraLoading(false)
            val c = cameraStateContent
            c.removeAllViews()
            c.addView(stateCard("▲", title, body,
                actionLabel = "Retry", error = true) {
                hideSheet(cameraStateCard)
                closeCamera()
                openCamera()
            })
            c.addView(secondaryButton("Dismiss") { hideSheet(cameraStateCard) }
                .apply {
                    val lp = LinearLayout.LayoutParams(-1, -2)
                    lp.topMargin = dp(Gx.Space.sm); layoutParams = lp
                })
            showSheet(cameraStateCard)
        }
    }

    private fun pickPhotoSize(option: PhotoSizeOption) {
        photoSizeChoice = option
        caps?.cameraId?.let {
            prefs.edit().putString("photoSize_$it", "${option.width}x${option.height}").apply()
        }
        showStatus("Photo ${option.label}" +
            if (option.highRes) " · ultra-high-res sensor mode" else "")
        refreshMpBar()
        restartSession()
        if (::settingsSheet.isInitialized &&
            settingsSheet.visibility == View.VISIBLE) refreshSettings()
    }

    private fun pickPhotoAspect(aspect: PhotoSizes.Aspect) {
        photoAspect = aspect
        savePrefs()
        // Re-resolve against the new aspect; default back to best quality.
        val options = currentPhotoOptions()
        photoSizeChoice = options.firstOrNull()
        photoSizeChoice?.let { pickPhotoSize(it) } ?: refreshSettings()
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            usbConnected = intent?.getBooleanExtra("connected", false) == true
            val wasUvc = uvcActive
            uvcActive = intent?.getBooleanExtra("uvc", false) == true
            if (uvcActive && !wasUvc) {
                // System webcam service needs the camera: release ours.
                closeCamera()
                showStatus("Webcam mode ON — PC sees this phone as a USB camera", 4200)
            }
            if (::webcamSheet.isInitialized && webcamSheet.visibility == View.VISIBLE)
                refreshWebcamSheet()
        }
    }
    private var usbReceiverRegistered = false

    private fun registerUsbReceiver() {
        if (usbReceiverRegistered) return
        try {
            registerReceiver(usbReceiver,
                IntentFilter("android.hardware.usb.action.USB_STATE"))
            usbReceiverRegistered = true
        } catch (_: Exception) {}
    }

    private fun unregisterUsbReceiver() {
        if (!usbReceiverRegistered) return
        try { unregisterReceiver(usbReceiver) } catch (_: Exception) {}
        usbReceiverRegistered = false
    }

    private fun webcamStatus(): UsbWebcamStatus =
        UsbWebcam.probe(this, usbConnected, uvcActive)

    private fun openUsbSettings() {
        val actions = listOf(
            "android.settings.USB_SETTINGS",
            "android.settings.CONNECTED_DEVICE_SETTINGS",
            Settings.ACTION_SETTINGS
        )
        for (action in actions) {
            try {
                startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {}
        }
        toast("Plug in USB, then tap the USB notification and choose Webcam")
    }

    private fun buildWebcamSheet(): FrameLayout {
        val sheet = FrameLayout(this).apply {
            setBackgroundColor(0xB8070A12.toInt()) // gx-black scrim 72%
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideSheet(this) }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Gx.Color.glassPanel, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(Gx.Space.xl), dp(Gx.Space.md), dp(Gx.Space.xl), dp(Gx.Space.xl))
            isClickable = true
        }
        panel.addView(dragHandle())
        val scroll = ScrollView(this)
        webcamContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(webcamContent)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(panel, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(Gx.Space.md); rightMargin = dp(Gx.Space.md)
            bottomMargin = dp(Gx.Space.md)
        })
        return sheet
    }

    private fun refreshWebcamSheet() {
        if (!::webcamContent.isInitialized) return
        val c = webcamContent
        c.removeAllViews()
        val status = webcamStatus()
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        titleRow.addView(label("USB webcam", Gx.Type.title, Gx.Color.textPrimary,
            bold = true, gravity = Gravity.START).apply {
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        titleRow.addView(spacer(0, weight = 1f))
        titleRow.addView(secondaryButton("Done") { hideSheet(webcamSheet) })
        c.addView(titleRow)
        c.addView(label(
            (if (status.supported || status.uvcActive) "● " else "▲ ") + status.headline,
            Gx.Type.body, if (status.supported || status.uvcActive) Gx.Color.success
            else Gx.Color.warning, bold = true, gravity = Gravity.START)
            .apply {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                setPadding(0, dp(Gx.Space.md), 0, dp(Gx.Space.sm))
                setLineSpacing(0f, 1.25f)
            })
        c.addView(label(status.detail, Gx.Type.bodySmall, Gx.Color.textSecondary,
            gravity = Gravity.START).apply { setLineSpacing(0f, 1.3f) })
        c.addView(label(
            "USB: ${if (usbConnected) "connected" else "not connected"} · " +
                "Android ${Build.VERSION.RELEASE} · " +
                "system webcam service: ${if (status.servicePresent) "found" else "not found"}",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(10), 0, 0) })
        c.addView(sectionTitle("EXACT STEPS"))
        UsbWebcam.steps.forEachIndexed { i, step ->
            c.addView(label("${i + 1}. $step", Gx.Type.bodySmall, Gx.Color.textSecondary,
                gravity = Gravity.START).apply {
                setPadding(0, dp(4), 0, 0); setLineSpacing(0f, 1.3f)
            })
        }
        c.addView(label(
            "Honest limit: switching the phone to a UVC camera is a system " +
                "function (Android DeviceAsWebcam). No normal app can do it " +
                "for you or add it where the maker disabled it — Lens GX6 " +
                "detects support, releases the camera when webcam mode " +
                "starts, and guides the taps. Lens/zoom/HD are controlled " +
                "in the system webcam preview notification.",
            Gx.Type.bodySmall, Gx.Color.textSecondary, gravity = Gravity.START
        ).apply { setPadding(0, dp(14), 0, 0); setLineSpacing(0f, 1.3f) })
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(Gx.Space.lg), 0, 0)
        }
        row.addView(primaryButton("Open USB settings") { openUsbSettings() },
            LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(spacer(dp(Gx.Space.sm)))
        row.addView(secondaryButton("Refresh status") { refreshWebcamSheet() },
            LinearLayout.LayoutParams(0, -2, 1f))
        c.addView(row)
    }

    // ---------------------------------------------------- permission overlay
    private fun buildPermissionOverlay(): FrameLayout {
        val wrap = FrameLayout(this).apply {
            setBackgroundColor(Gx.Color.bg)
            visibility = View.GONE
            isClickable = true
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = rounded(Gx.Color.surface, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(Gx.Space.xxl), dp(Gx.Space.xxl), dp(Gx.Space.xxl), dp(Gx.Space.xxl))
        }
        panel.addView(label("LENS GX6", Gx.Type.headline, Gx.Color.textPrimary, bold = true))
        panel.addView(label(getString(R.string.permission_title), Gx.Type.bodyLarge,
            Gx.Color.success, bold = true).apply {
            setPadding(0, dp(Gx.Space.md), 0, dp(Gx.Space.sm))
            if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        })
        panel.addView(label(getString(R.string.permission_body), Gx.Type.body,
            Gx.Color.textSecondary).apply { setLineSpacing(0f, 1.3f) })
        panel.addView(primaryButton(getString(R.string.permission_grant)) {
            requestPermissions()
        }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(Gx.Space.xl)
            layoutParams = lp
        })
        panel.addView(secondaryButton(getString(R.string.permission_settings)) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) { toast("Open Settings → Apps → Lens GX6") }
        }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(Gx.Space.md)
            layoutParams = lp
        })
        panel.addView(label(getString(R.string.credit), Gx.Type.caption,
            Gx.Color.textSecondary).apply { setPadding(0, dp(Gx.Space.lg), 0, 0) })
        wrap.addView(panel, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.CENTER
            leftMargin = dp(Gx.Space.xl); rightMargin = dp(Gx.Space.xl)
        })
        return wrap
    }

    private fun hasCameraPermission(): Boolean =
        checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun hasAudioPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestPermissions() {
        val wanted = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT <= 28) wanted += Manifest.permission.WRITE_EXTERNAL_STORAGE
        requestPermissions(wanted.toTypedArray(), 42)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasCameraPermission()) {
            permissionOverlay.visibility = View.GONE
            if (!hasAudioPermission()) showStatus("No mic permission — video will be silent")
            if (textureView.isAvailable) openCamera()
        } else {
            permissionOverlay.visibility = View.VISIBLE
        }
    }

    // ----------------------------------------------------------------- touch
    private fun attachTouch(view: View) {
        val scaleDetector = ScaleGestureDetector(this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val (zMin, zMax) = zoomRange()
                    val maxPinch = max(zMax / max(lensZoomRatio, 0.1f), 1f)
                    val minPinch = min(zMin / max(lensZoomRatio, 0.1f), 1f)
                    zoom = (zoom * detector.scaleFactor).coerceIn(minPinch, maxPinch)
                    zoomPill.text = String.format(Locale.US, "%.1f×", effectiveZoom())
                    zoomPill.visibility = View.VISIBLE
                    mainHandler.removeCallbacks(hideZoom)
                    mainHandler.postDelayed(hideZoom, 1200)
                    if (!zoomUpdatePending) {
                        zoomUpdatePending = true
                        mainHandler.postDelayed({
                            zoomUpdatePending = false; updatePreview()
                        }, 16)
                    }
                    return true
                }
            })
        val tapDetector = GestureDetector(this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    tapFocus(e.x, e.y, view.width, view.height)
                    return true
                }
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    val (_, zMax) = zoomRange()
                    zoom = if (zoom > 1.05f) 1f
                    else min(2f, max(zMax / max(lensZoomRatio, 0.1f), 1f))
                    zoomPill.text = String.format(Locale.US, "%.1f×", effectiveZoom())
                    zoomPill.visibility = View.VISIBLE
                    mainHandler.removeCallbacks(hideZoom)
                    mainHandler.postDelayed(hideZoom, 1200)
                    updatePreview()
                    return true
                }
            })
        view.setOnTouchListener { v, event ->
            scaleDetector.onTouchEvent(event)
            if (!scaleDetector.isInProgress) tapDetector.onTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
            true
        }
    }

    private val hideZoom = Runnable { zoomPill.visibility = View.GONE }
    private val hideStatus = Runnable {
        if (!recording && ::statusPill.isInitialized) statusPill.animateOutGone()
    }

    private fun showStatus(text: String, hideAfterMs: Long = 2600) {
        runOnUiThread {
            val wasHidden = statusPill.visibility != View.VISIBLE
            statusPill.text = text
            statusPill.visibility = View.VISIBLE
            if (wasHidden) statusPill.animateIn()
            mainHandler.removeCallbacks(hideStatus)
            if (hideAfterMs > 0) mainHandler.postDelayed(hideStatus, hideAfterMs)
        }
    }

    private fun toast(text: String) =
        runOnUiThread { Toast.makeText(this, text, Toast.LENGTH_SHORT).show() }

    // ------------------------------------------------------------- mode/flow
    private fun selectMode(newMode: Mode) {
        if (recording) { showStatus("Stop recording first"); return }
        if (newMode == mode) return
        val wasVideo = isVideoLike()
        mode = newMode
        refreshModeUi()
        if (mode == Mode.WEBCAM) { refreshWebcamSheet(); showSheet(webcamSheet) }
        else if (::webcamSheet.isInitialized) webcamSheet.visibility = View.GONE
        overlay.showPortraitGuide = mode == Mode.PORTRAIT
        refreshMpBar()
        applyPreviewProfile()
        refreshTopIcons()
        when (mode) {
            Mode.SLOMO -> showStatus(
                if (slomoFps() > 60) "Slo-mo · ${slomoFps()} fps where supported"
                else "Slo-mo · this lens reports no high-speed mode, recording 60 fps", 3600)
            Mode.PHOTO -> showStatus(
                "Photo · max ${caps?.maxJpegMp ?: "sensor"} · ${profileLabel()}")
            Mode.VIDEO -> showStatus(
                "Video · ${videoSize?.let { "${it.width}×${it.height}" } ?: "4K if supported"}" +
                    if (hasAudioPermission()) "" else " · silent (no mic permission)")
            Mode.PORTRAIT -> showStatus("Portrait · centre subject in the oval · Natural · no fake blur", 3600)
            Mode.WEBCAM -> showStatus("USB webcam — plug into PC, tap USB notification, choose Webcam", 4200)
            Mode.NIGHT -> showStatus(
                if (caps?.manualSensor == true)
                    "Night · longer exposure, ISO capped — hold steady"
                else "Night · auto exposure + HQ noise reduction on this phone", 3600)
        }
        if (wasVideo != isVideoLike() || mode == Mode.SLOMO || newMode == Mode.SLOMO) restartSession() else updatePreview()
    }

    private fun refreshModeUi() {
        for ((m, tv) in modeLabels) {
            val active = m == mode
            tv.setTextColor(if (active) 0xFFFFFFFF.toInt() else Gx.Color.hudTextDim)
            tv.isSelected = active
            tv.contentDescription = modeTitle(m) + " mode" +
                if (active) ", selected" else ""
            tv.typeface = if (active)
                android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD)
            else android.graphics.Typeface.DEFAULT
            tv.background = null
            tv.text = if (active) "• ${modeTitle(m)}" else modeTitle(m)
        }
        shutterInner.background = android.graphics.drawable.GradientDrawable().apply {
            shape = if (recording)
                android.graphics.drawable.GradientDrawable.RECTANGLE
            else android.graphics.drawable.GradientDrawable.OVAL
            cornerRadius = if (recording) dp(10).toFloat() else 0f
            setColor(if (isVideoLike()) Gx.Color.brandRedStrong else 0xFFFFFFFF.toInt())
        }
        if (::shutterButton.isInitialized) {
            shutterButton.contentDescription = when {
                recording -> "Stop recording"
                mode == Mode.WEBCAM -> "Open USB webcam setup"
                isVideoLike() -> "Start recording"
                else -> "Take photo"
            }
        }
        val lp = shutterInner.layoutParams as FrameLayout.LayoutParams
        val size = if (recording) dp(34) else dp(64)
        lp.width = size; lp.height = size
        shutterInner.layoutParams = lp
        centreActiveMode()
    }

    private fun centreActiveMode() {
        if (!::modeScroll.isInitialized) return
        val tv = modeLabels[mode] ?: return
        modeScroll.post {
            val target = tv.left + tv.width / 2 - modeScroll.width / 2
            modeScroll.smoothScrollTo(target.coerceAtLeast(0), 0)
        }
    }

    private fun cycleFlash() {
        flashMode = when (flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.OFF
        }
        refreshTopIcons()
        savePrefs()
        showStatus(flashLabel())
        if (caps?.hasFlash != true && flashMode != FlashMode.OFF)
            showStatus("This camera reports no flash")
        updatePreview()
    }

    private fun switchCamera() {
        if (recording) { showStatus("Stop recording first"); return }
        useFront = !useFront
        selectedLensId = null; lensZoomRatio = 1f
        zoom = 1f; afRegions = null; aeRegions = null; retryLowPreview = false
        closeCamera()
        openCamera()
    }

    private fun applyPreviewProfile() {
        if (!::textureView.isInitialized) return
        val eff = effectiveProfile()
        if (eff == ColourProfiles.Profile.NATIVE) {
            textureView.setLayerType(View.LAYER_TYPE_NONE, null)
        } else {
            val matrix = ColourProfiles.colorMatrix(eff)
            val paint = if (matrix.size == 20)
                Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrix)) }
            else null
            textureView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
        }
    }

    // ------------------------------------------------------------ camera core
    private fun startBgThread() {
        if (bgThread != null) return
        bgThread = HandlerThread("gx6cam-bg").apply { start() }
        bgHandler = Handler(bgThread!!.looper)
    }

    private fun stopBgThread() {
        bgThread?.quitSafely()
        try { bgThread?.join(500) } catch (_: InterruptedException) {}
        bgThread = null; bgHandler = null
    }

    /**
     * Scan the phone's lenses and pick: the user's tapped lens, else the
     * best main lens as 1x (logical multi-camera when offered, so the
     * main shot gets the phone's best processing).
     */
    private fun pickCamera() {
        allCaps = DeviceInfo.cameras(cameraManager)
        // Cameras that failed to open once are treated as hidden
        // physical lenses from now on: zoom route, never opened again.
        val candidates = allCaps.map {
            val c = it.toCandidate()
            if (c.cameraId in failedOpenIds) c.copy(openable = false) else c
        }
        lensOptions = LensScanner.buildOptions(candidates, front = useFront)
        val wanted = if (useFront) CameraMetadata.LENS_FACING_FRONT
        else CameraMetadata.LENS_FACING_BACK
        val option = selectedLens()
        val openId = option?.openCameraId
        // HARD RULE: only ever open an ID in cameraIdList. A hidden
        // physical lens ID (Samsung "6") must never reach openCamera().
        val openableIds = cameraManager.cameraIdList.toSet()
        caps = openId?.takeIf { it in openableIds }
            ?.let { id -> allCaps.firstOrNull { it.cameraId == id } }
            ?: lensOptions.firstOrNull { it.isMain }?.openCameraId
                ?.takeIf { it in openableIds }
                ?.let { id -> allCaps.firstOrNull { it.cameraId == id } }
            ?: allCaps.firstOrNull { it.facing == wanted && it.openable }
            ?: allCaps.firstOrNull { it.openable }
        caps?.let {
            useFront = it.facing == CameraMetadata.LENS_FACING_FRONT
            if (selectedLensId == null) {
                selectedLensId = lensOptions.firstOrNull { o -> o.isMain }?.cameraId
                    ?: it.cameraId
            }
            // Keep the zoom ratio in sync with the selected pill.
            lensOptions.firstOrNull { o -> o.cameraId == selectedLensId }
                ?.let { o -> lensZoomRatio = o.zoomRatio }
        }
        refreshLensPills()
        runOnUiThread {
            caps?.aeCompensationRange?.let { range ->
                evSteps = evSteps.coerceIn(range.lower, range.upper)
                evSlider?.let { slider ->
                    slider.max = max(range.upper - range.lower, 1)
                    slider.progress = evSteps - range.lower
                }
                evValue?.text = evLabel()
            }
        }
    }

    /**
     * A camera failed to open: remember it, reroute that lens through
     * zoom on the logical main camera, and reopen — silently. The user
     * just sees their lens working; no error toast, ever.
     */
    private fun fallbackToZoomRoute(failedId: String?) {
        // Loop guard: if the logical main itself keeps failing (e.g.
        // another app holds the camera), stop and say so plainly.
        if (failedId != null && failedId in failedOpenIds &&
            failedId == lensOptions.firstOrNull { it.isMain }?.openCameraId) {
            synchronized(lock) { opening = false }
            showCameraError("Camera is busy",
                "Another app may be holding the camera. Close other " +
                    "camera apps, then tap Retry.")
            return
        }
        if (failedId != null) failedOpenIds += failedId
        synchronized(lock) { opening = false }
        mainHandler.post {
            pickCamera()
            val main = lensOptions.firstOrNull { it.isMain }
            if (caps == null || caps?.cameraId == failedId) {
                selectedLensId = main?.cameraId
                lensZoomRatio = main?.zoomRatio ?: 1f
            }
            openCamera()
        }
    }

    private fun openCamera() {
        synchronized(lock) {
            if (cameraDevice != null || opening || !textureView.isAvailable) return
            if (!hasCameraPermission()) return
            opening = true
        }
        setCameraLoading(true)
        startBgThread()
        pickCamera()
        val id = caps?.cameraId ?: run {
            opening = false
            showCameraError("No camera found",
                "Lens GX6 couldn't find a camera on this device. " +
                    "If another app is using it, close that app, then tap Retry.")
            return
        }
        try {
            @Suppress("MissingPermission")
            cameraManager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    synchronized(lock) { cameraDevice = device; opening = false }
                    setCameraLoading(false)
                    if (::cameraStateCard.isInitialized)
                        runOnUiThread { cameraStateCard.visibility = View.GONE }
                    mainHandler.postDelayed({ maybeShowTip() }, 2500)
                    setupSizes()
                    createSession()
                    refreshLensPills()
                    val lens = selectedLens()
                    showStatus(
                        if (useFront) "Front camera"
                        else "${lens?.label ?: "1"}×" +
                            (lens?.equivMm?.takeIf { it > 0f }
                                ?.let { " · ${it.toInt()}mm" } ?: "") +
                            if (lensOptions.size > 1)
                                " · ${lensOptions.size} lenses — tap to switch" else ""
                    )
                }
                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    synchronized(lock) {
                        if (cameraDevice === device) cameraDevice = null
                        opening = false
                    }
                    // Disconnected while opening (hidden physical lens):
                    // reroute through zoom silently.
                    if (device.id !in cameraManager.cameraIdList ||
                        device.id in failedOpenIds) {
                        fallbackToZoomRoute(device.id)
                    }
                }
                override fun onError(device: CameraDevice, error: Int) {
                    val failedId = device.id
                    device.close()
                    synchronized(lock) {
                        if (cameraDevice === device) cameraDevice = null
                        opening = false
                    }
                    // Never surface a raw camera error for a lens tap:
                    // mark it unopenable and reach it by zoom instead.
                    Log.w(TAG, "camera $failedId error $error — zoom-route fallback")
                    fallbackToZoomRoute(failedId)
                }
            }, bgHandler)
        } catch (e: Exception) {
            // e.g. CAMERA_DISCONNECTED for a hidden physical ID:
            // silent zoom-route fallback, no error toast.
            Log.w(TAG, "openCamera $id failed — zoom-route fallback", e)
            opening = false
            fallbackToZoomRoute(id)
        }
    }

    private fun closeCamera() {
        setCameraLoading(false)
        synchronized(lock) {
            try { session?.close() } catch (_: Exception) {}
            session = null
            try { cameraDevice?.close() } catch (_: Exception) {}
            cameraDevice = null
            try { imageReader?.close() } catch (_: Exception) {}
            imageReader = null
            try { mediaRecorder?.release() } catch (_: Exception) {}
            mediaRecorder = null
            try { previewSurface?.release() } catch (_: Exception) {}
            previewSurface = null
            opening = false
        }
    }

    private fun restartSession() {
        if (cameraDevice == null) { openCamera(); return }
        try { session?.close() } catch (_: Exception) {}
        session = null
        setupSizes()
        createSession()
    }

    /** Highest streams the device offers: max JPEG, 4K video, max preview. */
    private fun setupSizes() {
        val id = caps?.cameraId ?: return
        val chars = cameraManager.getCameraCharacteristics(id)
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return

        // Megapixel selector: only sizes this lens really supports
        // (incl. ultra-high-res, e.g. 200 MP), saved choice per lens,
        // default = largest = best quality.
        val options = currentPhotoOptions()
        val saved = prefs.getString("photoSize_$id", "")?.split("x")
        photoSizeChoice = PhotoSizes.resolve(
            options,
            saved?.getOrNull(0)?.toIntOrNull() ?: 0,
            saved?.getOrNull(1)?.toIntOrNull() ?: 0
        )
        jpegSize = photoSizeChoice?.let { Size(it.width, it.height) }
            ?: map.getOutputSizes(ImageFormat.JPEG)
                ?.maxByOrNull { it.width.toLong() * it.height }
        refreshMpBar()
        maybeShowRecommendation()

        val videoSizes = map.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        videoSize = if (mode == Mode.SLOMO && slomoFps() > 60) {
            val hs = caps?.highSpeedSizes.orEmpty()
            hs.firstOrNull { it.width == 1920 && it.height == 1080 }
                ?: hs.filter { it.width <= 1920 && it.height <= 1080 }
                    .maxByOrNull { it.width.toLong() * it.height }
                ?: hs.maxByOrNull { it.width.toLong() * it.height }
                ?: videoSizes.firstOrNull { it.width == 1280 && it.height == 720 }
        } else when (videoQuality) {
            "1080" -> videoSizes.firstOrNull { it.width == 1920 && it.height == 1080 }
                ?: videoSizes.filter { it.width <= 1920 && it.height <= 1080 }
                    .maxByOrNull { it.width.toLong() * it.height }
                ?: videoSizes.minByOrNull { it.width.toLong() * it.height }
            else -> videoSizes.firstOrNull { it.width == 3840 && it.height == 2160 }
                ?: videoSizes.filter { it.width <= 3840 && it.height <= 2160 }
                    .maxByOrNull { it.width.toLong() * it.height }
                ?: videoSizes.maxByOrNull { it.width.toLong() * it.height }
        }

        val target = if (isVideoLike()) videoSize else jpegSize
        val targetAspect = target?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
        var previewCandidates = map.getOutputSizes(SurfaceTexture::class.java)?.toList().orEmpty()
        if (retryLowPreview) {
            previewCandidates = previewCandidates.filter {
                it.width.toLong() * it.height <= 1920L * 1080L
            }.ifEmpty { previewCandidates }
        }
        previewSize = previewCandidates
            .filter { abs(it.width.toFloat() / it.height - targetAspect) < 0.03f }
            .maxByOrNull { it.width.toLong() * it.height }
            ?: previewCandidates.maxByOrNull { it.width.toLong() * it.height }

        // (Re)create the still reader at full JPEG size.
        try { imageReader?.close() } catch (_: Exception) {}
        jpegSize?.let { size ->
            imageReader = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 2)
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = try { reader.acquireLatestImage() } catch (_: Exception) { null }
                if (image != null) {
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        val m = pendingMode; val o = pendingOrientation
                        val f = pendingFront; val prof = pendingProfile
                        Thread { savePhoto(bytes, m, o, f, prof) }.start()
                    } catch (e: Exception) {
                        Log.e(TAG, "savePhoto", e); showStatus("Save failed: ${e.message}")
                    } finally { image.close() }
                }
            }, bgHandler)
        }
        runOnUiThread {
            previewSize?.let { textureView.surfaceTexture?.setDefaultBufferSize(it.width, it.height) }
            if (textureView.width > 0) configureTransform(textureView.width, textureView.height)
        }
    }

    private fun getPreviewSurface(): Surface? {
        val texture = textureView.surfaceTexture ?: return null
        val existing = previewSurface
        if (existing != null && existing.isValid) return existing
        return Surface(texture).also { previewSurface = it }
    }

    private fun createSession() {
        val device = cameraDevice ?: return
        val texture = textureView.surfaceTexture ?: return
        previewSize?.let { texture.setDefaultBufferSize(it.width, it.height) }
        val previewSurface = getPreviewSurface() ?: return
        val surfaces = mutableListOf(previewSurface)
        if (isVideoLike()) {
            if (!prepareRecorder()) {
                showCameraError("Video setup failed",
                    "This camera refused the video settings. Tap " +
                        "Retry, or choose a smaller video quality " +
                        "in Settings.")
                return
            }
            mediaRecorder?.surface?.let { surfaces += it }
        } else {
            imageReader?.surface?.let { surfaces += it }
        }
        val callback = object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    synchronized(lock) { session = s }
                    startPreview(previewSurface)
                }
                override fun onConfigureFailed(s: CameraCaptureSession) {
                    if (!retryLowPreview) {
                        // Max preview + max JPEG is too much for some phones:
                        // fall back to a 1080p preview, keep full-size capture.
                        retryLowPreview = true
                        showStatus("Preview lowered for this phone — capture stays full size")
                        setupSizes(); createSession()
                    } else {
                        showCameraError("Camera session failed",
                            "The preview couldn't start on this lens. " +
                                "Tap Retry, or flip to the other camera " +
                                "with the ⟲ button.")
                    }
                }
            }
        try {
            @Suppress("DEPRECATION")
            if (mode == Mode.SLOMO && slomoFps() > 60) {
                device.createConstrainedHighSpeedCaptureSession(surfaces, callback, bgHandler)
            } else {
                device.createCaptureSession(surfaces, callback, bgHandler)
            }
        } catch (e: Exception) {
            Log.e(TAG, "createSession", e)
            showStatus("Camera session error: ${e.message}")
        }
    }

    private fun startPreview(previewSurface: Surface? = null) {
        if (recording) { updatePreview(); return }
        val device = cameraDevice ?: return
        val s = session ?: return
        try {
            val template = if (isVideoLike())
                CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = device.createCaptureRequest(template)
            val surface = previewSurface ?: getPreviewSurface() ?: return
            builder.addTarget(surface)
            if (isVideoLike()) mediaRecorder?.surface?.let { builder.addTarget(it) }
            applyCommonSettings(builder, forStill = false)
            if (mode == Mode.SLOMO && slomoFps() > 60 &&
                s is android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
            ) {
                s.setRepeatingBurst(s.createHighSpeedRequestList(builder.build()), null, bgHandler)
            } else {
                s.setRepeatingRequest(builder.build(), null, bgHandler)
            }
        } catch (e: Exception) {
            Log.e(TAG, "startPreview", e)
        }
    }

    private fun updatePreview() {
        if (session == null || cameraDevice == null) return
        startPreview()
    }

    private fun applyCommonSettings(builder: CaptureRequest.Builder, forStill: Boolean) {
        val id = caps?.cameraId ?: return
        val chars = cameraManager.getCameraCharacteristics(id)

        val useHdr = hdrOn && caps?.hdrScene == true && !isVideoLike()
        if (useHdr) {
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
            builder.set(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_HDR)
        } else {
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        }
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("NewApi")
            builder.set(
                CaptureRequest.SENSOR_PIXEL_MODE,
                if (photoSizeChoice?.highRes == true)
                    CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION
                else CameraMetadata.SENSOR_PIXEL_MODE_DEFAULT
            )
        }
        if (mode == Mode.SLOMO && slomoFps() > 60) {
            val fps = slomoFps()
            builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                android.util.Range(fps, fps))
        }
        builder.set(
            CaptureRequest.CONTROL_AF_MODE,
            if (isVideoLike()) CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            else CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
        )
        afRegions?.let { if ((caps?.maxAfRegions ?: 0) > 0) builder.set(CaptureRequest.CONTROL_AF_REGIONS, it) }
        aeRegions?.let { if ((caps?.maxAeRegions ?: 0) > 0) builder.set(CaptureRequest.CONTROL_AE_REGIONS, it) }

        // White balance + lock.
        builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
        builder.set(CaptureRequest.CONTROL_AWB_LOCK, wbLocked)

        // Exposure compensation (auto modes only; Night still may go manual).
        caps?.aeCompensationRange?.let { range ->
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                evSteps.coerceIn(range.lower, range.upper))
        }

        // Lens + pinch zoom. CONTROL_ZOOM_RATIO on the logical camera
        // is how hidden physical lenses (.6/3/5 on Samsung) are really
        // reached — the HAL switches lenses itself. Crop region is the
        // fallback where zoom ratio is unavailable (zoom > 1 only).
        val (zMin, zMax) = zoomRange()
        val wanted = effectiveZoom()
        if (Build.VERSION.SDK_INT >= 30 && caps?.logicalMulti == true) {
            @Suppress("NewApi")
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO,
                LensScanner.clampZoomRatio(wanted, zMin, zMax))
            // No crop region here: zoom ratio owns the framing.
        } else if (Build.VERSION.SDK_INT >= 30 && wanted < 1f) {
            @Suppress("NewApi")
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO,
                LensScanner.clampZoomRatio(wanted, zMin, zMax))
        } else {
            cropRegion(chars)?.let { builder.set(CaptureRequest.SCALER_CROP_REGION, it) }
        }

        // Stabilisation + quality processing where the phone offers it.
        val ois = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        if (ois?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true) {
            builder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
        }
        if (isVideoLike()) {
            val vs = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
            if (vs?.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON) == true) {
                builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
            }
        }
        val nrModes = chars.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
        if (nrModes?.contains(CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY) == true &&
            (mode == Mode.NIGHT || mode == Mode.PORTRAIT || forStill)
        ) {
            builder.set(CaptureRequest.NOISE_REDUCTION_MODE,
                CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY)
        }

        // Flash / torch.
        if (isVideoLike()) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            builder.set(
                CaptureRequest.FLASH_MODE,
                if (flashMode == FlashMode.ON) CameraMetadata.FLASH_MODE_TORCH
                else CameraMetadata.FLASH_MODE_OFF
            )
        } else {
            builder.set(
                CaptureRequest.CONTROL_AE_MODE, when (flashMode) {
                    FlashMode.OFF -> CameraMetadata.CONTROL_AE_MODE_ON
                    FlashMode.AUTO -> CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH
                    FlashMode.ON -> CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                }
            )
            builder.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
        }

        // Night preview: let frames run longer (lower minimum fps) if allowed.
        if (mode == Mode.NIGHT && !forStill) {
            val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ranges?.filter { it.upper <= 30 }
                ?.minByOrNull { it.lower }
                ?.let { builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
        }
    }

    private fun cropRegion(chars: CameraCharacteristics): Rect? {
        val active = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return null
        val eff = effectiveZoom()
        if (eff <= 1.01f) return active
        val w = (active.width() / eff).toInt().coerceAtLeast(16)
        val h = (active.height() / eff).toInt().coerceAtLeast(16)
        val left = active.left + (active.width() - w) / 2
        val top = active.top + (active.height() - h) / 2
        return Rect(left, top, left + w, top + h)
    }

    private fun tapFocus(x: Float, y: Float, viewW: Int, viewH: Int) {
        val id = caps?.cameraId ?: return
        if (viewW <= 0 || viewH <= 0) return
        overlay.showFocus(x, y)
        val chars = cameraManager.getCameraCharacteristics(id)
        val crop = cropRegion(chars) ?: return
        val nx = (x / viewW).coerceIn(0f, 1f)
        val ny = (y / viewH).coerceIn(0f, 1f)
        // View (upright) -> sensor (landscape) coordinates.
        val (sx, sy) = when (caps?.sensorOrientation ?: 90) {
            90 -> ny to (1f - nx)
            270 -> (1f - ny) to nx
            180 -> (1f - nx) to (1f - ny)
            else -> nx to ny
        }
        val cx = crop.left + (sx * crop.width()).toInt()
        val cy = crop.top + (sy * crop.height()).toInt()
        val halfW = max(crop.width() / 16, 16)
        val halfH = max(crop.height() / 16, 16)
        val rect = Rect(
            (cx - halfW).coerceAtLeast(crop.left), (cy - halfH).coerceAtLeast(crop.top),
            (cx + halfW).coerceAtMost(crop.right), (cy + halfH).coerceAtMost(crop.bottom)
        )
        val region = arrayOf(MeteringRectangle(rect, MeteringRectangle.METERING_WEIGHT_MAX))
        if ((caps?.maxAfRegions ?: 0) > 0) afRegions = region
        if ((caps?.maxAeRegions ?: 0) > 0) aeRegions = region

        val device = cameraDevice ?: return
        val s = session ?: return
        try {
            val template = if (isVideoLike())
                CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = device.createCaptureRequest(template)
            builder.addTarget(getPreviewSurface() ?: return)
            if (isVideoLike()) mediaRecorder?.surface?.let { builder.addTarget(it) }
            applyCommonSettings(builder, forStill = false)
            builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            s.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession, request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    val af = result.get(CaptureResult.CONTROL_AF_STATE)
                    val locked = af == CameraMetadata.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                        af == CameraMetadata.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
                    runOnUiThread { overlay.showFocus(x, y, locked) }
                    updatePreview()   // back to continuous AF, regions kept
                }
                override fun onCaptureFailed(
                    session: CameraCaptureSession, request: CaptureRequest,
                    failure: CaptureFailure
                ) { updatePreview() }
            }, bgHandler)
        } catch (e: Exception) {
            Log.e(TAG, "tapFocus", e); updatePreview()
        }
    }

    // ---------------------------------------------------------------- capture
    private fun jpegOrientation(): Int {
        val sensor = caps?.sensorOrientation ?: 90
        return if (useFront) (sensor + deviceOrientationDeg) % 360
        else (sensor - deviceOrientationDeg + 360) % 360
    }

    private fun onShutter() {
        if (mode == Mode.WEBCAM) {
            refreshWebcamSheet(); showSheet(webcamSheet)
        } else if (isVideoLike()) {
            if (recording) stopRecording() else startRecording()
        } else {
            capturePhoto()
        }
    }

    private fun capturePhoto() {
        val device = cameraDevice ?: run { showStatus("Camera not ready yet"); return }
        val s = session ?: run { showStatus("Camera not ready yet"); return }
        val reader = imageReader ?: run { showStatus("Camera not ready yet"); return }
        pendingMode = mode
        pendingOrientation = jpegOrientation()
        pendingFront = useFront
        pendingProfile = effectiveProfile()
        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            builder.addTarget(reader.surface)
            applyCommonSettings(builder, forStill = true)
            builder.set(CaptureRequest.JPEG_QUALITY, jpegQuality.toByte())
            builder.set(CaptureRequest.JPEG_ORIENTATION, pendingOrientation)

            if (mode == Mode.NIGHT && caps?.manualSensor == true) {
                // Real Night: ~1/10s exposure, ISO capped at 800, where the
                // phone exposes manual sensor control. Hold steady.
                val expRange = caps?.exposureTimeRangeNs
                val isoRange = caps?.sensitivityRange
                if (expRange != null && isoRange != null) {
                    builder.set(CaptureRequest.CONTROL_AE_MODE,
                        CameraMetadata.CONTROL_AE_MODE_OFF)
                    val exposureNs = 100_000_000L.coerceIn(expRange.lower, expRange.upper)
                    builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureNs)
                    builder.set(CaptureRequest.SENSOR_FRAME_DURATION, exposureNs)
                    builder.set(CaptureRequest.SENSOR_SENSITIVITY,
                        800.coerceIn(isoRange.lower, isoRange.upper))
                    builder.set(CaptureRequest.FLASH_MODE, CameraMetadata.FLASH_MODE_OFF)
                    showStatus("Night capture · 1/10s · ISO ≤800 — hold steady")
                }
            }
            s.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(
                    session: CameraCaptureSession, request: CaptureRequest,
                    failure: CaptureFailure
                ) { showStatus("Capture failed (${failure.reason}) — try again") }
            }, bgHandler)
            shutterFeedback()
        } catch (e: Exception) {
            Log.e(TAG, "capturePhoto", e)
            showStatus("Capture error: ${e.message}")
        }
    }

    private fun shutterFeedback() {
        runOnUiThread {
            whiteFlash.animate().alpha(0.85f).setDuration(60).withEndAction {
                whiteFlash.animate().alpha(0f).setDuration(180).start()
            }.start()
            try {
                val vibrator = getSystemService(Vibrator::class.java)
                vibrator?.vibrate(VibrationEffect.createOneShot(18, VibrationEffect.DEFAULT_AMPLITUDE))
            } catch (_: Exception) {}
        }
    }

    /** Runs on the background thread. */
    private fun savePhoto(
        jpegBytes: ByteArray, shotMode: Mode, shotOrientation: Int,
        shotFront: Boolean, shotProfile: ColourProfiles.Profile
    ) {
        val dir = mediaDir(Environment.DIRECTORY_PICTURES)
        val file = File(dir, "GX6_${timestamp()}.jpg")
        val needsProcessing = shotProfile != ColourProfiles.Profile.NATIVE ||
            shotMode == Mode.PORTRAIT
        var processed = false
        if (needsProcessing) {
            processed = try {
                var bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                    ?: throw IllegalStateException("decode failed")
                // Upright it (re-encoding drops EXIF orientation), and mirror
                // selfies so they match what the preview showed.
                val matrix = Matrix()
                if (shotOrientation != 0) matrix.postRotate(shotOrientation.toFloat())
                if (shotFront) matrix.postScale(-1f, 1f)
                if (!matrix.isIdentity) {
                    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                    if (rotated !== bmp) bmp.recycle()
                    bmp = rotated
                }
                if (shotMode == Mode.PORTRAIT) {
                    bmp = centreCrop45(bmp)
                }
                val graded = ColourProfiles.applyToBitmap(bmp, shotProfile)
                FileOutputStream(file).use { out ->
                    graded.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
                }
                if (graded !== bmp) graded.recycle()
                bmp.recycle()
                true
            } catch (e: OutOfMemoryError) {
                Log.e(TAG, "profile OOM, saving native", e); false
            } catch (e: Exception) {
                Log.e(TAG, "profile failed, saving native", e); false
            }
        }
        if (!processed) {
            // Native: the sensor JPEG byte-for-byte, nothing recompressed.
            FileOutputStream(file).use { it.write(jpegBytes) }
        }
        publishToGallery(file, "image/jpeg", "DCIM/GX6Cam")
        lastCapture = file
        val mp = jpegSize?.let {
            String.format(Locale.US, "%.1f MP", it.width.toLong() * it.height / 1_000_000.0)
        } ?: ""
        runOnUiThread {
            refreshGalleryStrip()
            showStatus("Saved $mp · long-press thumbnail to share full quality")
        }
    }

    private fun centreCrop45(src: Bitmap): Bitmap {
        val portrait = src.height >= src.width
        val targetW: Int; val targetH: Int
        if (portrait) {
            targetH = src.height
            targetW = min(src.width, (src.height * 4f / 5f).toInt())
        } else {
            targetW = src.width
            targetH = min(src.height, (src.width * 4f / 5f).toInt())
        }
        if (targetW == src.width && targetH == src.height) return src
        val x = (src.width - targetW) / 2
        val y = (src.height - targetH) / 2
        val cropped = Bitmap.createBitmap(src, x, y, targetW, targetH)
        if (cropped !== src) src.recycle()
        return cropped
    }

    // ------------------------------------------------------------------ video
    private fun prepareRecorder(): Boolean {
        val size = videoSize ?: return false
        return try {
            try { mediaRecorder?.release() } catch (_: Exception) {}
            val file = File(mediaDir(Environment.DIRECTORY_MOVIES), "GX6_${timestamp()}.mp4")
            recorderFile = file
            @Suppress("DEPRECATION")
            val recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this)
            else MediaRecorder()
            val withAudio = hasAudioPermission()
            if (withAudio) recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(file.absolutePath)
            recorder.setVideoEncodingBitRate(
                when {
                    mode == Mode.SLOMO -> 40_000_000
                    size.width >= 3840 && videoQuality == "4k_max" -> 45_000_000
                    size.width >= 3840 -> 25_000_000
                    size.width >= 1920 -> 16_000_000
                    else -> 8_000_000
                }
            )
            recorder.setVideoFrameRate(
                if (mode == Mode.SLOMO) max(slomoFps(), 60) else 30)
            recorder.setVideoSize(size.width, size.height)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (withAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(192_000)
                recorder.setAudioSamplingRate(48_000)
            }
            preparedOrientation = jpegOrientation()
            recorder.setOrientationHint(preparedOrientation)
            recorder.prepare()
            mediaRecorder = recorder
            true
        } catch (e: Exception) {
            Log.e(TAG, "prepareRecorder", e)
            false
        }
    }

    private fun startRecording() {
        val recorder = mediaRecorder ?: run {
            showStatus("Video not ready — reopening camera"); restartSession(); return
        }
        if (jpegOrientation() != preparedOrientation) {
            // Orientation hint is baked at prepare time; re-prepare so the
            // clip is not sideways, then let the user tap record again.
            showStatus("Orientation updated — tap record again")
            restartSession()
            return
        }
        try {
            recorder.start()
            recording = true
            recordStartedAt = System.currentTimeMillis()
            runOnUiThread { refreshModeUi() }
            mainHandler.post(recordTimer)
        } catch (e: Exception) {
            Log.e(TAG, "startRecording", e)
            showStatus("Recording failed to start: ${e.message}")
            restartSession()
        }
    }

    private fun stopRecording(restart: Boolean = true) {
        if (!recording) return
        recording = false
        mainHandler.removeCallbacks(recordTimer)
        val file = recorderFile
        var ok = true
        try { mediaRecorder?.stop() } catch (e: Exception) {
            ok = false
            Log.e(TAG, "stopRecording (too short?)", e)
        }
        try { mediaRecorder?.reset() } catch (_: Exception) {}
        runOnUiThread { refreshModeUi() }
        if (ok && file != null && file.exists() && file.length() > 0) {
            lastCapture = file
            Thread {
                publishToGallery(file, "video/mp4", "Movies/GX6Cam")
                runOnUiThread {
                    refreshGalleryStrip()
                    showStatus("Video saved · long-press thumbnail to share full quality")
                }
            }.start()
        } else {
            file?.delete()
            showStatus("Recording too short — nothing saved")
        }
        // Fresh recorder + session, ready for the next take.
        if (restart && isVideoLike() && cameraDevice != null) restartSession()
        // An update found while recording prompts only now.
        val pending = pendingUpdatePrompt
        if (pending != null) {
            pendingUpdatePrompt = null
            mainHandler.postDelayed({ showUpdatePrompt(pending) }, 800)
        }
    }

    // -------------------------------------------------------- storage / share
    private fun mediaDir(type: String): File {
        val base = getExternalFilesDir(type) ?: File(filesDir, type)
        val dir = File(base, "GX6Cam")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    /** Copy into the public gallery (DCIM/GX6Cam, Movies/GX6Cam). The app
     *  file stays the share original, served full-quality via FileProvider. */
    private fun publishToGallery(file: File, mime: String, relativePath: String) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                if (Build.VERSION.SDK_INT >= 29) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val collection = if (mime.startsWith("video"))
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val uri = contentResolver.insert(collection, values) ?: return
            contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            }
        } catch (e: Exception) {
            // Gallery copy is a bonus; the original file is already saved.
            Log.w(TAG, "publishToGallery", e)
        }
    }

    private fun recentCaptures(): List<File> {
        val files = mutableListOf<File>()
        for (type in listOf(Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_MOVIES)) {
            mediaDir(type).listFiles()?.let { files += it }
        }
        return files.filter { it.isFile && it.length() > 0 }
            .sortedByDescending { it.lastModified() }
            .take(8)
    }

    private fun refreshGalleryStrip() {
        val recent = recentCaptures()
        if (lastCapture == null) lastCapture = recent.firstOrNull()
        if (!::galleryThumb.isInitialized) return
        val latest = recent.firstOrNull()
        runOnUiThread {
            if (::galleryEmpty.isInitialized)
                galleryEmpty.visibility = if (latest == null) View.VISIBLE else View.GONE
            galleryThumb.contentDescription = if (latest == null) "No captures yet"
                else "Last capture — tap to view, long-press to share"
        }
        if (latest != null) {
            lastCapture = latest
            loadThumbnail(latest, galleryThumb)
        }
    }

    private fun loadThumbnail(file: File, into: ImageView) {
        Thread {
            val bmp: Bitmap? = try {
                if (file.extension.equals("mp4", ignoreCase = true)) {
                    if (Build.VERSION.SDK_INT >= 29)
                        ThumbnailUtils.createVideoThumbnail(file, Size(160, 160), null)
                    else @Suppress("DEPRECATION")
                        ThumbnailUtils.createVideoThumbnail(
                            file.absolutePath, MediaStore.Video.Thumbnails.MINI_KIND)
                } else {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)
                }
            } catch (_: Exception) { null }
            if (bmp != null) runOnUiThread {
                into.setImageBitmap(bmp)
                into.alpha = 0f
                into.animate().alpha(1f).setDuration(Gx.Motion.sheetMs).start()
            }
        }.start()
    }

    /** Share the original file, full quality, to any app the user picks. */
    private fun shareFile(file: File) {
        val uri = GxFileProvider.uriFor(this, file) ?: run {
            toast("Could not share this file"); return
        }
        val mime = if (file.extension.equals("mp4", true)) "video/mp4" else "image/jpeg"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, getString(R.string.share_full_quality)))
        } catch (_: Exception) {
            toast("No app found to share to")
        }
    }

    private fun viewFile(file: File) {
        val uri = GxFileProvider.uriFor(this, file) ?: return
        val mime = if (file.extension.equals("mp4", true)) "video/mp4" else "image/jpeg"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            clipData = ClipData.newUri(contentResolver, file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { startActivity(intent) } catch (_: Exception) {
            toast("No viewer app found — long-press to share instead")
        }
    }

    // ------------------------------------------------------------- TextureView
    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        previewSize?.let { surface.setDefaultBufferSize(it.width, it.height) }
        configureTransform(width, height)
        if (hasCameraPermission()) openCamera()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        configureTransform(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        closeCamera()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    /** Centre-crop the preview to fill the screen without stretching. */
    private fun configureTransform(viewWidth: Int, viewHeight: Int) {
        val size = previewSize ?: return
        if (viewWidth <= 0 || viewHeight <= 0) return
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay.rotation
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val bufferRect = RectF(0f, 0f, size.height.toFloat(), size.width.toFloat())
        val centreX = viewRect.centerX(); val centreY = viewRect.centerY()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            bufferRect.offset(centreX - bufferRect.centerX(), centreY - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = max(
                viewHeight.toFloat() / size.height,
                viewWidth.toFloat() / size.width
            )
            matrix.postScale(scale, scale, centreX, centreY)
            matrix.postRotate((90 * (rotation - 2)).toFloat(), centreX, centreY)
        } else {
            bufferRect.offset(centreX - bufferRect.centerX(), centreY - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = max(
                viewHeight.toFloat() / size.width,
                viewWidth.toFloat() / size.height
            )
            matrix.postScale(scale, scale, centreX, centreY)
        }
        textureView.setTransform(matrix)
    }

    // ------------------------------------------------- in-app updater (v1.4)
    /** Dialog theme matching the chosen appearance (GX §12). */
    private fun dialogTheme(): Int =
        if (Gx.light) R.style.Theme_GX6Cam_Dialog_Light
        else R.style.Theme_GX6Cam_Dialog

    private fun currentVersion(): String = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName
            ?.takeIf { it.isNotBlank() } ?: FALLBACK_VERSION
    } catch (e: Exception) {
        FALLBACK_VERSION
    }

    private fun setUpdateStatus(text: String) {
        updateStatusText = text
        updateStatusView?.apply {
            this.text = text
            visibility = if (text.isBlank()) View.GONE else View.VISIBLE
        }
    }

    private fun setUpdateBusy(busy: Boolean) {
        updateBusy = busy
        updateCheckChip?.apply {
            isEnabled = !busy
            alpha = if (busy) 0.5f else 1f
        }
    }

    // Background check on launch: throttled to once per 6 hours,
    // completely silent unless a newer version is found. Runs on its
    // own thread after the viewfinder is up, and the prompt is held
    // while recording or while the permission overlay is showing —
    // it never covers or interrupts shooting.
    private fun backgroundUpdateCheck() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        if (updateBusy || updateDialogShowing) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("lastUpdateCheckMs", 0L) < UPDATE_CHECK_INTERVAL_MS) return
        setUpdateBusy(true)
        updateIo.execute {
            val result = Updater.checkLatest(currentVersion())
            mainHandler.post {
                setUpdateBusy(false)
                if (isFinishing || isDestroyed) return@post
                when (result) {
                    is UpdateCheck.Ok -> {
                        prefs.edit().putLong("lastUpdateCheckMs",
                            System.currentTimeMillis()).apply()
                        val release = result.release
                        if (UpdateLogic.isNewer(release.version, currentVersion()) &&
                            release.apk != null &&
                            release.version != prefs.getString("dismissedUpdateVersion", null)
                        ) {
                            if (recording ||
                                (::permissionOverlay.isInitialized &&
                                    permissionOverlay.visibility == View.VISIBLE)
                            ) pendingUpdatePrompt = release
                            else showUpdatePrompt(release)
                        }
                    }
                    is UpdateCheck.Err -> {
                        // Silent in the background. Rate-limiting still
                        // stamps the throttle so we back off properly.
                        if (result.rateLimited) {
                            prefs.edit().putLong("lastUpdateCheckMs",
                                System.currentTimeMillis()).apply()
                        }
                    }
                }
            }
        }
    }

    // Manual check from Settings: bypasses the 6-hour throttle and
    // the "Later" dismissal, and always reports a result.
    private fun manualUpdateCheck() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        if (updateBusy) return
        setUpdateBusy(true)
        setUpdateStatus("Checking for updates…")
        updateIo.execute {
            val result = Updater.checkLatest(currentVersion())
            mainHandler.post {
                setUpdateBusy(false)
                if (isFinishing || isDestroyed) return@post
                when (result) {
                    is UpdateCheck.Ok -> {
                        prefs.edit().putLong("lastUpdateCheckMs",
                            System.currentTimeMillis()).apply()
                        val release = result.release
                        when {
                            !UpdateLogic.isNewer(release.version, currentVersion()) ->
                                setUpdateStatus(
                                    "You're up to date — Lens GX6 ${currentVersion()} " +
                                        "is the latest version."
                                )
                            release.apk == null -> setUpdateStatus(
                                "Lens GX6 ${release.version} is out, but no APK was " +
                                    "attached to the release yet. Try again later, or " +
                                    "download it from GitHub Releases."
                            )
                            else -> {
                                setUpdateStatus(
                                    "Update available: Lens GX6 ${release.version} " +
                                        "(you have ${currentVersion()})."
                                )
                                showUpdatePrompt(release)
                            }
                        }
                    }
                    is UpdateCheck.Err -> {
                        if (result.rateLimited) {
                            prefs.edit().putLong("lastUpdateCheckMs",
                                System.currentTimeMillis()).apply()
                        }
                        setUpdateStatus(result.message)
                    }
                }
            }
        }
    }

    private fun showUpdatePrompt(release: ReleaseInfo) {
        if (isFinishing || isDestroyed || updateDialogShowing || updateBusy) return
        if (recording) { pendingUpdatePrompt = release; return }
        val notes = UpdateLogic.notesSummary(release.notes)
        val message = buildString {
            append("You have Lens GX6 ${currentVersion()}. ")
            append("Version ${release.version} is available.")
            if (notes.isNotBlank()) append("\n\n").append(notes)
            append(
                "\n\nThe update downloads inside the app, then Android asks " +
                    "you to tap Install once — sideloaded apps can't install " +
                    "silently. Your photos, videos and settings stay as they are."
            )
        }
        updateDialogShowing = true
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("Update available — Lens GX6 ${release.version}")
            .setMessage(message)
            .setPositiveButton("Download & install") { _, _ -> downloadAndInstall(release) }
            .setNegativeButton("Later") { _, _ ->
                prefs.edit().putString("dismissedUpdateVersion", release.version).apply()
                setUpdateStatus(
                    "Lens GX6 ${release.version} is available whenever you're " +
                        "ready — tap “Check for updates” to get it."
                )
            }
            .setOnDismissListener { updateDialogShowing = false }
            .show()
    }

    private fun downloadAndInstall(release: ReleaseInfo) {
        val asset = release.apk ?: return
        if (updateBusy) return
        setUpdateBusy(true)
        downloadCancelled = false

        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(Gx.Color.success)
            progressBackgroundTintList =
                ColorStateList.valueOf(Gx.Color.surfaceElevated)
            layoutParams = LinearLayout.LayoutParams(-1, dp(6))
            contentDescription = "Update download progress"
        }
        val pctLabel = label("Starting download…", Gx.Type.body, Gx.Color.textSecondary,
            gravity = Gravity.START).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(0, dp(Gx.Space.md), 0, 0)
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(Gx.Space.xxl), dp(Gx.Space.lg), dp(Gx.Space.xxl), dp(Gx.Space.xs))
            addView(bar)
            addView(pctLabel)
        }
        val dialog = AlertDialog.Builder(this, dialogTheme())
            .setTitle("Downloading Lens GX6 ${release.version}")
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ -> downloadCancelled = true }
            .create()
        dialog.show()
        setUpdateStatus("Downloading Lens GX6 ${release.version}…")

        // Basename only, whatever the release asset is called.
        val safeName = asset.name.substringAfterLast('/').substringAfterLast('\\')
            .ifBlank { "gx6-cam-v${release.version}-release.apk" }
        val dest = File(File(cacheDir, "updates"), safeName)
        updateIo.execute {
            val file = Updater.downloadApk(
                asset, dest,
                isCancelled = { downloadCancelled },
                onProgress = { pct ->
                    mainHandler.post {
                        if (pct < 0) {
                            bar.isIndeterminate = true
                            pctLabel.text = "Downloading…"
                        } else {
                            bar.isIndeterminate = false
                            bar.progress = pct
                            pctLabel.text = "Downloading… $pct%"
                        }
                    }
                }
            )
            mainHandler.post {
                try { dialog.dismiss() } catch (e: Exception) { }
                setUpdateBusy(false)
                if (isFinishing || isDestroyed) return@post
                when {
                    downloadCancelled -> setUpdateStatus(
                        "Download cancelled. You're still on Lens GX6 " +
                            "${currentVersion()} — tap “Check for updates” any " +
                            "time to try again."
                    )
                    file == null -> {
                        setUpdateStatus(
                            "The update download didn't finish. Check your " +
                                "internet connection and tap “Check for updates” " +
                                "to try again."
                        )
                        toast("Update download failed. Nothing was installed.")
                    }
                    canInstallPackages() -> {
                        setUpdateStatus(
                            "Downloaded Lens GX6 ${release.version}. Android's " +
                                "installer is open — tap Install to finish updating."
                        )
                        launchInstaller(file)
                    }
                    else -> {
                        // Downloaded already, so after the user allows
                        // installs in Settings we resume straight to the
                        // installer — no second download.
                        pendingInstallFile = file
                        setUpdateStatus(
                            "Downloaded Lens GX6 ${release.version}. Android " +
                                "needs your OK before Lens GX6 can install it."
                        )
                        showInstallPermissionDialog(release)
                    }
                }
            }
        }
    }

    private fun canInstallPackages(): Boolean =
        if (Build.VERSION.SDK_INT >= 26) packageManager.canRequestPackageInstalls()
        else true

    private fun showInstallPermissionDialog(release: ReleaseInfo) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this, dialogTheme())
            .setTitle("One Android OK needed")
            .setMessage(
                "Lens GX6 ${release.version} is downloaded and ready. Android " +
                    "doesn't let apps installed outside Google Play update " +
                    "themselves until you allow it once:\n\n" +
                    "On the next screen, turn on “Allow from this source” for " +
                    "Lens GX6, then come back — the install will continue " +
                    "where it left off. You can turn it off again any time in " +
                    "Android Settings."
            )
            .setPositiveButton("Open Settings") { _, _ ->
                awaitingInstallPermission = true
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    awaitingInstallPermission = false
                    setUpdateStatus(
                        "Couldn't open Android Settings from here. Open " +
                            "Settings → Apps → Lens GX6 → Install unknown apps, " +
                            "allow it, then tap “Check for updates” again."
                    )
                }
            }
            .setNegativeButton("Not now") { _, _ ->
                setUpdateStatus(
                    "Lens GX6 ${release.version} is downloaded but not " +
                        "installed. Tap “Check for updates” when you're ready."
                )
            }
            .show()
    }

    private fun launchInstaller(file: File) {
        try {
            val uri = ApkProvider.uriFor(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                // Belt and braces for installers that read the grant
                // from ClipData instead of the intent flag.
                clipData = ClipData.newRawUri("Lens GX6 update", uri)
            }
            startActivity(intent)
        } catch (e: Exception) {
            setUpdateStatus(
                "Couldn't open Android's installer. You can download the " +
                    "update yourself from GitHub Releases instead."
            )
            toast("Couldn't open Android's installer.")
        }
    }

    companion object {
        private const val TAG = "GX6Cam"
        // Keep in step with versionName in build-apk.sh and
        // app/build.gradle.kts (only used if PackageManager fails).
        private const val FALLBACK_VERSION = "1.5"
        private const val UPDATE_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000 // 6 hours
    }
}

// GX6 Cam — full-quality native camera. Shoot at the sensor's best, then
// share the original file to any app (TikTok / Instagram / Shorts / …) so
// the only compression is the one that app does on upload.
// Native Kotlin + Camera2, zero dependencies. No accounts, no ads, no limits.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
//
// Honest mode notes (also shown in-app):
//  • Portrait = Natural colour profile + centre 4:5 crop guide/crop.
//    No synthetic background blur is promised or faked.
//  • Night = longer exposure + capped ISO on phones that expose manual
//    sensor control; otherwise auto-exposure + high-quality noise reduction.
//  • Colour profiles apply to preview + photos. Video records native
//    colour (MediaRecorder has no colour-matrix stage without a GL pipe).
package com.geniusx6.gx6cam

import android.Manifest
import android.app.Activity
import android.content.ClipData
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
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.geniusx6.gx6cam.camera.CameraCaps
import com.geniusx6.gx6cam.camera.DeviceInfo
import com.geniusx6.gx6cam.colour.ColourProfiles
import com.geniusx6.gx6cam.ui.CameraOverlayView
import com.geniusx6.gx6cam.ui.Gx
import com.geniusx6.gx6cam.ui.chip
import com.geniusx6.gx6cam.ui.dp
import com.geniusx6.gx6cam.ui.label
import com.geniusx6.gx6cam.ui.rounded
import com.geniusx6.gx6cam.ui.setChipState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class MainActivity : Activity(), TextureView.SurfaceTextureListener {

    private enum class Mode { PHOTO, VIDEO, PORTRAIT, NIGHT }
    private enum class FlashMode { OFF, AUTO, ON }

    // ---- settings (persisted) ----
    private val prefs by lazy { getSharedPreferences("gx6cam", MODE_PRIVATE) }
    private var profile: ColourProfiles.Profile = ColourProfiles.Profile.NATURAL
    private var jpegQuality = 100
    private var videoQuality = "4k_max"   // 4k_max | 4k | 1080
    private var gridOn = false
    private var wbLocked = false
    private var flashMode = FlashMode.OFF

    // ---- UI ----
    private lateinit var textureView: TextureView
    private lateinit var overlay: CameraOverlayView
    private lateinit var statusPill: TextView
    private lateinit var zoomPill: TextView
    private lateinit var deviceChip: TextView
    private lateinit var flashChip: TextView
    private lateinit var gridChip: TextView
    private lateinit var wbChip: TextView
    private lateinit var profileChip: TextView
    private lateinit var evSlider: SeekBar
    private lateinit var evValue: TextView
    private lateinit var galleryStrip: LinearLayout
    private lateinit var galleryScroll: HorizontalScrollView
    private lateinit var shutterInner: View
    private lateinit var shareChip: TextView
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
        buildUi()
        refreshGalleryStrip()
        if (!hasCameraPermission()) {
            permissionOverlay.visibility = View.VISIBLE
            requestPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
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
        if (recording) stopRecording(restart = false)
        closeCamera()
        stopBgThread()
        orientationListener.disable()
        super.onPause()
    }

    private fun loadPrefs() {
        profile = try {
            ColourProfiles.Profile.valueOf(prefs.getString("profile", "NATURAL") ?: "NATURAL")
        } catch (_: Exception) { ColourProfiles.Profile.NATURAL }
        jpegQuality = prefs.getInt("jpegQuality", 100)
        videoQuality = prefs.getString("videoQuality", "4k_max") ?: "4k_max"
        gridOn = prefs.getBoolean("grid", false)
        wbLocked = prefs.getBoolean("wbLock", false)
        flashMode = try {
            FlashMode.valueOf(prefs.getString("flash", "OFF") ?: "OFF")
        } catch (_: Exception) { FlashMode.OFF }
    }

    private fun savePrefs() {
        prefs.edit()
            .putString("profile", profile.name)
            .putInt("jpegQuality", jpegQuality)
            .putString("videoQuality", videoQuality)
            .putBoolean("grid", gridOn)
            .putBoolean("wbLock", wbLocked)
            .putString("flash", flashMode.name)
            .apply()
    }

    // -------------------------------------------------------------------- UI
    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(Gx.Color.bgDeep) }

        textureView = TextureView(this).apply { surfaceTextureListener = this@MainActivity }
        root.addView(textureView, FrameLayout.LayoutParams(-1, -1))

        overlay = CameraOverlayView(this).apply { showGrid = gridOn }
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        attachTouch(overlay)

        whiteFlash = View(this).apply {
            setBackgroundColor(0xFFFFFFFF.toInt()); alpha = 0f; isClickable = false
        }
        root.addView(whiteFlash, FrameLayout.LayoutParams(-1, -1))

        // Top HUD: brand + device, then quick chips.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Gx.Color.glass)
            setPadding(dp(14), dp(10), dp(14), dp(8))
        }
        val brandRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        brandRow.addView(label("GX", 20f, Gx.Color.brandRedBright, bold = true))
        brandRow.addView(label("6 ", 20f, Gx.Color.brandGreenBright, bold = true))
        brandRow.addView(label("CAM", 20f, Gx.Color.textPrimary, bold = true))
        brandRow.addView(spacer(dp(10)))
        deviceChip = label(DeviceInfo.deviceLabel(), 12f, Gx.Color.textSecondary).apply {
            background = rounded(Gx.Color.chip, Gx.Radius.pill, Gx.Color.border)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { openSettings() }
        }
        brandRow.addView(deviceChip)
        brandRow.addView(spacer(0, weight = 1f))
        brandRow.addView(chip("⚙ Settings") { openSettings() })
        top.addView(brandRow)

        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        flashChip = chip(flashLabel(), flashMode != FlashMode.OFF) { cycleFlash() }
        gridChip = chip("Grid", gridOn) {
            gridOn = !gridOn; overlay.showGrid = gridOn; gridChip.setChipState(gridOn); savePrefs()
        }
        wbChip = chip("WB Lock", wbLocked) {
            wbLocked = !wbLocked; wbChip.setChipState(wbLocked); savePrefs(); updatePreview()
            showStatus(if (wbLocked) "White balance locked" else "White balance auto")
        }
        profileChip = chip(profileLabel(), profile != ColourProfiles.Profile.NATIVE) { openSettings() }
        chipRow.addView(flashChip); chipRow.addView(spacer(dp(8)))
        chipRow.addView(gridChip); chipRow.addView(spacer(dp(8)))
        chipRow.addView(wbChip); chipRow.addView(spacer(dp(8)))
        chipRow.addView(profileChip)
        top.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        })
        root.addView(top, FrameLayout.LayoutParams(-1, -2).apply { gravity = Gravity.TOP })

        statusPill = label("", 13f, Gx.Color.textPrimary, bold = true).apply {
            background = rounded(Gx.Color.glassPanel, Gx.Radius.pill, Gx.Color.border)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            visibility = View.GONE
        }
        root.addView(statusPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; topMargin = dp(118)
        })

        zoomPill = label("1.0×", 14f, Gx.Color.textPrimary, bold = true).apply {
            background = rounded(Gx.Color.glassPanel, Gx.Radius.pill, Gx.Color.brandGreen)
            setPadding(dp(14), dp(7), dp(14), dp(7))
            visibility = View.GONE
        }
        root.addView(zoomPill, FrameLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; bottomMargin = dp(256)
        })

        root.addView(buildBottomBar(), FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
        })

        settingsSheet = buildSettingsSheet()
        root.addView(settingsSheet, FrameLayout.LayoutParams(-1, -1))

        permissionOverlay = buildPermissionOverlay()
        root.addView(permissionOverlay, FrameLayout.LayoutParams(-1, -1))

        setContentView(root)
        applyPreviewProfile()
        refreshModeUi()
    }

    private fun buildBottomBar(): LinearLayout {
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Gx.Color.glass)
            setPadding(dp(14), dp(8), dp(14), dp(14))
        }

        // Gallery strip: most recent captures, tap = view, long-press = share.
        galleryStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        galleryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(galleryStrip)
            visibility = View.GONE
        }
        bottom.addView(galleryScroll, LinearLayout.LayoutParams(-1, dp(58)))

        // Exposure compensation.
        val evRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        evRow.addView(label("EV", 12f, Gx.Color.textMuted, bold = true))
        evSlider = SeekBar(this).apply {
            max = 12; progress = 6
            progressTintList = ColorStateList.valueOf(Gx.Color.brandGreenBright)
            thumbTintList = ColorStateList.valueOf(Gx.Color.brandRedBright)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val range = caps?.aeCompensationRange ?: return
                    evSteps = (range.lower + p).coerceIn(range.lower, range.upper)
                    evValue.text = evLabel()
                    updatePreview()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        evRow.addView(evSlider, LinearLayout.LayoutParams(0, -2, 1f))
        evValue = label("+0.0", 12f, Gx.Color.textSecondary, bold = true)
        evRow.addView(evValue)
        bottom.addView(evRow)

        // Modes.
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(6))
        }
        for (m in Mode.values()) {
            val tv = label(modeTitle(m), 14f, Gx.Color.textMuted, bold = false).apply {
                setPadding(dp(6), dp(10), dp(6), dp(10))
                isClickable = true; isFocusable = true
                setOnClickListener { selectMode(m) }
            }
            modeLabels[m] = tv
            modeRow.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        }
        bottom.addView(modeRow)

        // Share | shutter | flip.
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        }
        shareChip = chip("Share") {
            val f = lastCapture
            if (f != null && f.exists()) shareFile(f)
            else showStatus("Take a photo or video first")
        }
        left.addView(shareChip)
        left.addView(label("full quality", 11f, Gx.Color.textMuted).apply {
            setPadding(0, dp(3), 0, 0)
        })
        controls.addView(left, LinearLayout.LayoutParams(0, -2, 1f))

        val shutter = FrameLayout(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x00000000); setStroke(dp(4), Gx.Color.textPrimary)
            }
            isClickable = true; isFocusable = true
            contentDescription = "Shutter"
            setOnClickListener { onShutter() }
        }
        shutterInner = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(Gx.Color.brandRed)
            }
        }
        shutter.addView(shutterInner, FrameLayout.LayoutParams(dp(58), dp(58)).apply {
            gravity = Gravity.CENTER
        })
        controls.addView(shutter, LinearLayout.LayoutParams(dp(76), dp(76)))

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        }
        right.addView(chip("Flip ⟲") { switchCamera() })
        right.addView(label("front / back", 11f, Gx.Color.textMuted).apply {
            setPadding(0, dp(3), 0, 0)
        })
        controls.addView(right, LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(controls)
        return bottom
    }

    private fun spacer(widthDp: Int, weight: Float = 0f): View =
        View(this).apply {
            layoutParams = if (weight > 0f) LinearLayout.LayoutParams(0, 1, weight)
            else LinearLayout.LayoutParams(dp(widthDp), 1)
        }

    private fun modeTitle(m: Mode): String = when (m) {
        Mode.PHOTO -> "Photo"; Mode.VIDEO -> "Video"
        Mode.PORTRAIT -> "Portrait"; Mode.NIGHT -> "Night"
    }

    private fun flashLabel(): String = when (flashMode) {
        FlashMode.OFF -> "Flash Off"; FlashMode.AUTO -> "Flash Auto"; FlashMode.ON -> "Flash On"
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
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
            isClickable = true
            setOnClickListener { visibility = View.GONE }
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Gx.Color.glassPanel, Gx.Radius.xl, Gx.Color.border)
            setPadding(dp(20), dp(18), dp(20), dp(18))
            isClickable = true
        }
        val scroll = ScrollView(this)
        settingsContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(settingsContent)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        sheet.addView(panel, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.BOTTOM
            leftMargin = dp(10); rightMargin = dp(10); bottomMargin = dp(10)
        })
        return sheet
    }

    private fun openSettings() {
        refreshSettings()
        settingsSheet.visibility = View.VISIBLE
    }

    private fun sectionTitle(text: String): TextView =
        label(text, 13f, Gx.Color.brandGreenBright, bold = true, gravity = Gravity.START)
            .apply { setPadding(0, dp(16), 0, dp(8)) }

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
        titleRow.addView(label("GX6 Cam settings", 18f, Gx.Color.textPrimary, bold = true,
            gravity = Gravity.START))
        titleRow.addView(spacer(0, weight = 1f))
        titleRow.addView(chip("Done") { settingsSheet.visibility = View.GONE })
        c.addView(titleRow)

        c.addView(sectionTitle("THIS PHONE — AUTO-DETECTED"))
        c.addView(label(DeviceInfo.summary(this, caps), 13f, Gx.Color.textSecondary,
            gravity = Gravity.START).apply { setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("COLOUR PROFILE  (preview + photos)"))
        val profiles = listOf(
            ColourProfiles.Profile.NATURAL to "Natural",
            ColourProfiles.Profile.VIVID to "Vivid",
            ColourProfiles.Profile.NATIVE to "Native"
        )
        c.addView(optionRow(profiles.map { it.second to (profile == it.first) }) { i ->
            profile = profiles[i].first; savePrefs(); applyPreviewProfile()
            profileChip.text = profileLabel()
            profileChip.setChipState(profile != ColourProfiles.Profile.NATIVE)
            refreshSettings()
        })
        c.addView(label(
            "Natural = true-to-life GX6 grade. Vivid = punchier colour. " +
                "Native = untouched sensor JPEG. Portrait always uses Natural. " +
                "Video records native colour.",
            12f, Gx.Color.textMuted, gravity = Gravity.START
        ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("PHOTO QUALITY  (max sensor size always)"))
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
            if (mode == Mode.VIDEO && !recording) restartSession()
        })
        c.addView(label(
            "4K Max ≈ 45 Mbps where the camera supports 3840×2160; " +
                "smaller cameras use their largest size. Share sends the " +
                "original file — no recompression by GX6 Cam.",
            12f, Gx.Color.textMuted, gravity = Gravity.START
        ).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(0f, 1.25f) })

        c.addView(sectionTitle("HONEST MODES"))
        c.addView(label(
            "Portrait: Natural profile + centre 4:5 crop. No fake blur.\n" +
                "Night: longer exposure + capped ISO where the phone allows " +
                "manual sensor control, else auto + HQ noise reduction.\n" +
                "Tap to focus/expose · pinch to zoom · EV slider for brightness.",
            12f, Gx.Color.textMuted, gravity = Gravity.START
        ).apply { setLineSpacing(0f, 1.3f) })

        c.addView(label(
            "GX6 Cam v1.0 by GeniusX6 (Adhip Pandey) — free, unlimited",
            12f, Gx.Color.textSecondary, bold = true
        ).apply { setPadding(0, dp(20), 0, 0) })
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
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        panel.addView(label("GX6 CAM", 26f, Gx.Color.textPrimary, bold = true))
        panel.addView(label(getString(R.string.permission_title), 17f,
            Gx.Color.brandGreenBright, bold = true).apply { setPadding(0, dp(12), 0, dp(8)) })
        panel.addView(label(getString(R.string.permission_body), 14f,
            Gx.Color.textSecondary).apply { setLineSpacing(0f, 1.3f) })
        panel.addView(chip(getString(R.string.permission_grant), active = true) {
            requestPermissions()
        }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(20)
            layoutParams = lp
        })
        panel.addView(chip(getString(R.string.permission_settings)) {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) { toast("Open Settings → Apps → GX6 Cam") }
        }.apply {
            val lp = LinearLayout.LayoutParams(-1, -2); lp.topMargin = dp(10)
            layoutParams = lp
        })
        panel.addView(label(getString(R.string.credit), 12f, Gx.Color.textMuted)
            .apply { setPadding(0, dp(18), 0, 0) })
        wrap.addView(panel, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = Gravity.CENTER
            leftMargin = dp(20); rightMargin = dp(20)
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
                    val maxZoom = caps?.maxDigitalZoom ?: 1f
                    zoom = (zoom * detector.scaleFactor).coerceIn(1f, max(maxZoom, 1f))
                    zoomPill.text = String.format(Locale.US, "%.1f×", zoom)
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
                    zoom = if (zoom > 1.05f) 1f else min(2f, caps?.maxDigitalZoom ?: 1f)
                    zoomPill.text = String.format(Locale.US, "%.1f×", zoom)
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
    private val hideStatus = Runnable { if (!recording) statusPill.visibility = View.GONE }

    private fun showStatus(text: String, hideAfterMs: Long = 2600) {
        runOnUiThread {
            statusPill.text = text
            statusPill.visibility = View.VISIBLE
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
        val wasVideo = mode == Mode.VIDEO
        mode = newMode
        refreshModeUi()
        overlay.showPortraitGuide = mode == Mode.PORTRAIT
        applyPreviewProfile()
        profileChip.text = profileLabel()
        when (mode) {
            Mode.PHOTO -> showStatus(
                "Photo · max ${caps?.maxJpegMp ?: "sensor"} · ${profileLabel()}")
            Mode.VIDEO -> showStatus(
                "Video · ${videoSize?.let { "${it.width}×${it.height}" } ?: "4K if supported"}" +
                    if (hasAudioPermission()) "" else " · silent (no mic permission)")
            Mode.PORTRAIT -> showStatus("Portrait · centre subject in the oval · Natural · no fake blur", 3600)
            Mode.NIGHT -> showStatus(
                if (caps?.manualSensor == true)
                    "Night · longer exposure, ISO capped — hold steady"
                else "Night · auto exposure + HQ noise reduction on this phone", 3600)
        }
        if (wasVideo != (mode == Mode.VIDEO)) restartSession() else updatePreview()
    }

    private fun refreshModeUi() {
        for ((m, tv) in modeLabels) {
            val active = m == mode
            tv.setTextColor(if (active) Gx.Color.textPrimary else Gx.Color.textMuted)
            tv.typeface = if (active)
                android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD)
            else android.graphics.Typeface.DEFAULT
            tv.background = if (active)
                rounded(Gx.Color.chipActive, Gx.Radius.pill, Gx.Color.brandGreenBright)
            else null
        }
        shutterInner.background = android.graphics.drawable.GradientDrawable().apply {
            shape = if (recording)
                android.graphics.drawable.GradientDrawable.RECTANGLE
            else android.graphics.drawable.GradientDrawable.OVAL
            cornerRadius = if (recording) dp(10).toFloat() else 0f
            setColor(Gx.Color.brandRed)
        }
        val lp = shutterInner.layoutParams as FrameLayout.LayoutParams
        val size = if (recording) dp(34) else dp(58)
        lp.width = size; lp.height = size
        shutterInner.layoutParams = lp
    }

    private fun cycleFlash() {
        flashMode = when (flashMode) {
            FlashMode.OFF -> FlashMode.AUTO
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.OFF
        }
        flashChip.text = flashLabel()
        flashChip.setChipState(flashMode != FlashMode.OFF)
        savePrefs()
        if (caps?.hasFlash != true && flashMode != FlashMode.OFF)
            showStatus("This camera reports no flash")
        updatePreview()
    }

    private fun switchCamera() {
        if (recording) { showStatus("Stop recording first"); return }
        useFront = !useFront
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

    private fun pickCamera() {
        allCaps = DeviceInfo.cameras(cameraManager)
        val wanted = if (useFront) CameraMetadata.LENS_FACING_FRONT
        else CameraMetadata.LENS_FACING_BACK
        caps = allCaps.firstOrNull { it.facing == wanted } ?: allCaps.firstOrNull()
        caps?.let { useFront = it.facing == CameraMetadata.LENS_FACING_FRONT }
        runOnUiThread {
            deviceChip.text = "${DeviceInfo.deviceLabel()} · ${caps?.facingLabel ?: ""}"
            // EV slider follows this camera's real compensation range.
            caps?.aeCompensationRange?.let { range ->
                evSlider.max = max(range.upper - range.lower, 1)
                evSteps = evSteps.coerceIn(range.lower, range.upper)
                evSlider.progress = evSteps - range.lower
                evValue.text = evLabel()
            }
        }
    }

    private fun openCamera() {
        synchronized(lock) {
            if (cameraDevice != null || opening || !textureView.isAvailable) return
            if (!hasCameraPermission()) return
            opening = true
        }
        startBgThread()
        pickCamera()
        val id = caps?.cameraId ?: run {
            opening = false; showStatus("No camera found on this device"); return
        }
        try {
            @Suppress("MissingPermission")
            cameraManager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    synchronized(lock) { cameraDevice = device; opening = false }
                    setupSizes()
                    createSession()
                    runOnUiThread {
                        showStatus("${caps?.facingLabel} camera · photo max " +
                            "${caps?.maxJpegMp} · video max " +
                            "${caps?.maxVideo?.let { "${it.width}×${it.height}" } ?: "—"}")
                    }
                }
                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    synchronized(lock) {
                        if (cameraDevice === device) cameraDevice = null
                        opening = false
                    }
                }
                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    synchronized(lock) {
                        if (cameraDevice === device) cameraDevice = null
                        opening = false
                    }
                    showStatus("Camera error $error — close other camera apps and reopen")
                }
            }, bgHandler)
        } catch (e: Exception) {
            opening = false
            Log.e(TAG, "openCamera", e)
            showStatus("Could not open camera: ${e.message}")
        }
    }

    private fun closeCamera() {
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

        jpegSize = map.getOutputSizes(ImageFormat.JPEG)
            ?.maxByOrNull { it.width.toLong() * it.height }

        val videoSizes = map.getOutputSizes(MediaRecorder::class.java)?.toList().orEmpty()
        videoSize = when (videoQuality) {
            "1080" -> videoSizes.firstOrNull { it.width == 1920 && it.height == 1080 }
                ?: videoSizes.filter { it.width <= 1920 && it.height <= 1080 }
                    .maxByOrNull { it.width.toLong() * it.height }
                ?: videoSizes.minByOrNull { it.width.toLong() * it.height }
            else -> videoSizes.firstOrNull { it.width == 3840 && it.height == 2160 }
                ?: videoSizes.filter { it.width <= 3840 && it.height <= 2160 }
                    .maxByOrNull { it.width.toLong() * it.height }
                ?: videoSizes.maxByOrNull { it.width.toLong() * it.height }
        }

        val target = if (mode == Mode.VIDEO) videoSize else jpegSize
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
        if (mode == Mode.VIDEO) {
            if (!prepareRecorder()) {
                showStatus("Video setup failed on this camera")
                return
            }
            mediaRecorder?.surface?.let { surfaces += it }
        } else {
            imageReader?.surface?.let { surfaces += it }
        }
        try {
            @Suppress("DEPRECATION")
            device.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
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
                        showStatus("Camera session failed — try flipping camera")
                    }
                }
            }, bgHandler)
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
            val template = if (mode == Mode.VIDEO)
                CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = device.createCaptureRequest(template)
            val surface = previewSurface ?: getPreviewSurface() ?: return
            builder.addTarget(surface)
            if (mode == Mode.VIDEO) mediaRecorder?.surface?.let { builder.addTarget(it) }
            applyCommonSettings(builder, forStill = false)
            s.setRepeatingRequest(builder.build(), null, bgHandler)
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

        builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        builder.set(
            CaptureRequest.CONTROL_AF_MODE,
            if (mode == Mode.VIDEO) CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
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

        // Zoom via crop region (works for preview, photo and video alike).
        cropRegion(chars)?.let { builder.set(CaptureRequest.SCALER_CROP_REGION, it) }

        // Stabilisation + quality processing where the phone offers it.
        val ois = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        if (ois?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true) {
            builder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
        }
        if (mode == Mode.VIDEO) {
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
        if (mode == Mode.VIDEO) {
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
        if (zoom <= 1.01f) return active
        val w = (active.width() / zoom).toInt().coerceAtLeast(16)
        val h = (active.height() / zoom).toInt().coerceAtLeast(16)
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
            val template = if (mode == Mode.VIDEO)
                CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = device.createCaptureRequest(template)
            builder.addTarget(getPreviewSurface() ?: return)
            if (mode == Mode.VIDEO) mediaRecorder?.surface?.let { builder.addTarget(it) }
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
        if (mode == Mode.VIDEO) {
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
            showStatus("Saved $mp · ${file.name} · tap Share for full quality")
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
                    size.width >= 3840 && videoQuality == "4k_max" -> 45_000_000
                    size.width >= 3840 -> 25_000_000
                    size.width >= 1920 -> 16_000_000
                    else -> 8_000_000
                }
            )
            recorder.setVideoFrameRate(30)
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
                    showStatus("Video saved · ${file.name} · tap Share for full quality")
                }
            }.start()
        } else {
            file?.delete()
            showStatus("Recording too short — nothing saved")
        }
        // Fresh recorder + session, ready for the next take.
        if (restart && mode == Mode.VIDEO && cameraDevice != null) restartSession()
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
        galleryStrip.removeAllViews()
        galleryScroll.visibility = if (recent.isEmpty()) View.GONE else View.VISIBLE
        recent.forEachIndexed { index, file ->
            val thumb = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = rounded(Gx.Color.surfaceElevated, Gx.Radius.md, Gx.Color.border)
                clipToOutline = true
                contentDescription = file.name
                isClickable = true
                setOnClickListener { viewFile(file) }
                setOnLongClickListener { shareFile(file); true }
            }
            val lp = LinearLayout.LayoutParams(dp(52), dp(52))
            if (index > 0) lp.leftMargin = dp(8)
            galleryStrip.addView(thumb, lp)
            loadThumbnail(file, thumb)
        }
        shareChip.setChipState(lastCapture != null)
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
            if (bmp != null) runOnUiThread { into.setImageBitmap(bmp) }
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

    companion object {
        private const val TAG = "GX6Cam"
    }
}

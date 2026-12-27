// GX6 Cam — device auto-detect: model, screen and what the selected camera
// can actually do, read from CameraCharacteristics (never assumed).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import java.util.Locale

data class CameraCaps(
    val cameraId: String,
    val facing: Int,                 // LENS_FACING_BACK / FRONT / EXTERNAL
    val sensorOrientation: Int,
    val maxJpeg: Size?,
    val maxVideo: Size?,
    val maxPreview: Size?,
    val maxDigitalZoom: Float,
    val hasFlash: Boolean,
    val hasOis: Boolean,
    val manualSensor: Boolean,
    val rawCapable: Boolean,
    val logicalMulti: Boolean,
    val hardwareLevel: Int,
    val focalLengths: FloatArray,
    val apertures: FloatArray,
    val exposureTimeRangeNs: android.util.Range<Long>?,
    val sensitivityRange: android.util.Range<Int>?,
    val aeCompensationRange: android.util.Range<Int>?,
    val aeCompensationStep: android.util.Rational?,
    val maxAfRegions: Int,
    val maxAeRegions: Int,
    val physicalIds: Set<String> = emptySet(),
    val parentId: String? = null,
    val sensorWidthMm: Float = 0f,
    val sensorHeightMm: Float = 0f,
    val equivFocalMm: Float = 0f,
    val hdrScene: Boolean = false,
    val highSpeedMaxFps: Int = 0,
    val highSpeedSizes: List<Size> = emptyList(),
    /** Every JPEG size this lens supports (megapixel selector). */
    val jpegSizes: List<Size> = emptyList(),
    /** Ultra-high-resolution JPEG sizes (e.g. 200 MP), API 31+ UHR sensor. */
    val highResJpegSizes: List<Size> = emptyList(),
    val ultraHighRes: Boolean = false
) {
    val isPhysical: Boolean get() = parentId != null
    fun toCandidate(): LensCandidate = LensCandidate(
        cameraId = cameraId, parentId = parentId,
        isFront = facing == CameraMetadata.LENS_FACING_FRONT,
        isLogical = logicalMulti,
        focalMm = focalLengths.firstOrNull() ?: 0f,
        equivMm = equivFocalMm,
        sensorAreaMm2 = sensorWidthMm * sensorHeightMm,
        jpegMp = maxJpeg?.let { it.width.toLong() * it.height / 1_000_000f } ?: 0f,
        hasOis = hasOis, hardwareLevel = hardwareLevel
    )
    val facingLabel: String
        get() = when (facing) {
            CameraMetadata.LENS_FACING_FRONT -> "Front"
            CameraMetadata.LENS_FACING_EXTERNAL -> "External"
            else -> "Back"
        }
    val maxJpegMp: String
        get() = maxJpeg?.let {
            String.format(Locale.US, "%.1f MP (%d×%d)", it.width.toLong() * it.height / 1_000_000.0, it.width, it.height)
        } ?: "—"
    val hardwareLevelLabel: String
        get() = when (hardwareLevel) {
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "Legacy"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "Limited"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "Full"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "Level 3"
            CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "External"
            else -> "Unknown"
        }
}

object DeviceInfo {

    fun deviceLabel(): String {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model"
    }

    fun screenLabel(context: Context): String {
        val dm = context.resources.displayMetrics
        @Suppress("DEPRECATION")
        val refresh = try {
            (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager)
                .defaultDisplay.refreshRate
        } catch (_: Exception) { 0f }
        val hz = if (refresh > 0f) String.format(Locale.US, " · %.0f Hz", refresh) else ""
        return "${dm.widthPixels}×${dm.heightPixels} · ${dm.densityDpi} dpi$hz"
    }

    fun androidLabel(): String = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    /**
     * Scan the phone: every logical camera plus every real physical lens
     * behind it (ultra-wide / main / tele), back cameras first.
     */
    fun cameras(manager: CameraManager): List<CameraCaps> {
        val out = mutableListOf<CameraCaps>()
        for (id in manager.cameraIdList) {
            val logical = try { caps(manager, id) } catch (_: Exception) { null } ?: continue
            out += logical
            for (physicalId in logical.physicalIds) {
                if (out.any { it.cameraId == physicalId }) continue
                try { out += caps(manager, physicalId, parentId = id) } catch (_: Exception) {}
            }
        }
        return out.sortedBy { if (it.facing == CameraMetadata.LENS_FACING_BACK) 0 else 1 }
    }

    fun caps(manager: CameraManager, cameraId: String, parentId: String? = null): CameraCaps {
        val c = manager.getCameraCharacteristics(cameraId)
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        fun largest(sizes: Array<Size>?): Size? =
            sizes?.maxByOrNull { it.width.toLong() * it.height }
        val capsArr = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: intArrayOf()
        val oisModes = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        val physicalIds = if (android.os.Build.VERSION.SDK_INT >= 28)
            try { c.physicalCameraIds ?: emptySet() } catch (_: Exception) { emptySet() }
        else emptySet()
        val sensorSize = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val focals = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: floatArrayOf()
        val sceneModes = c.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES) ?: intArrayOf()
        val hsSizes = try { map?.highSpeedVideoSizes?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
        val hsMaxFps = hsSizes.maxOfOrNull { size ->
            try {
                map?.getHighSpeedVideoFpsRangesFor(size)?.maxOfOrNull { it.upper } ?: 0
            } catch (_: Exception) { 0 }
        } ?: 0
        return CameraCaps(
            cameraId = cameraId,
            facing = c.get(CameraCharacteristics.LENS_FACING) ?: CameraMetadata.LENS_FACING_BACK,
            sensorOrientation = c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90,
            maxJpeg = largest(map?.getOutputSizes(ImageFormat.JPEG)),
            maxVideo = largest(map?.getOutputSizes(MediaRecorder::class.java)),
            maxPreview = largest(map?.getOutputSizes(android.graphics.SurfaceTexture::class.java)),
            maxDigitalZoom = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f,
            hasFlash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true,
            hasOis = oisModes?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true,
            manualSensor = capsArr.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR),
            rawCapable = capsArr.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW),
            logicalMulti = capsArr.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA),
            hardwareLevel = c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                ?: CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED,
            focalLengths = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS) ?: floatArrayOf(),
            apertures = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES) ?: floatArrayOf(),
            exposureTimeRangeNs = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE),
            sensitivityRange = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE),
            aeCompensationRange = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE),
            aeCompensationStep = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP),
            maxAfRegions = c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF) ?: 0,
            maxAeRegions = c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE) ?: 0,
            physicalIds = physicalIds,
            parentId = parentId,
            sensorWidthMm = sensorSize?.width ?: 0f,
            sensorHeightMm = sensorSize?.height ?: 0f,
            equivFocalMm = LensScanner.equivFocalMm(
                focals.firstOrNull() ?: 0f, sensorSize?.width ?: 0f, sensorSize?.height ?: 0f),
            hdrScene = sceneModes.contains(CameraMetadata.CONTROL_SCENE_MODE_HDR),
            highSpeedMaxFps = hsMaxFps,
            highSpeedSizes = hsSizes,
            jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList() ?: emptyList(),
            highResJpegSizes = if (android.os.Build.VERSION.SDK_INT >= 31) {
                try {
                    @Suppress("NewApi")
                    map?.getHighResolutionOutputSizes(ImageFormat.JPEG)?.toList()
                        ?: emptyList()
                } catch (_: Exception) { emptyList() }
            } else emptyList(),
            ultraHighRes = android.os.Build.VERSION.SDK_INT >= 31 &&
                capsArr.contains(
                    CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR)
        )
    }

    /** Human summary shown in Settings — honest about what this phone exposes. */
    fun summary(context: Context, caps: CameraCaps?): String {
        val sb = StringBuilder()
        sb.append(deviceLabel()).append('\n')
        sb.append(androidLabel()).append(" · ").append(screenLabel(context)).append('\n')
        if (caps == null) {
            sb.append("Camera: detecting…")
            return sb.toString()
        }
        sb.append("${caps.facingLabel} camera ${caps.cameraId} · ${caps.hardwareLevelLabel}")
        if (caps.logicalMulti) sb.append(" · logical multi-camera")
        sb.append('\n')
        sb.append("Photo max ${caps.maxJpegMp}")
        caps.maxVideo?.let { sb.append(" · Video max ${it.width}×${it.height}") }
        sb.append('\n')
        sb.append(String.format(Locale.US, "Zoom to %.1f×", caps.maxDigitalZoom))
        if (caps.focalLengths.isNotEmpty())
            sb.append(" · " + caps.focalLengths.joinToString("/") {
                String.format(Locale.US, "%.1fmm", it)
            })
        if (caps.apertures.isNotEmpty())
            sb.append(" · f/" + caps.apertures.joinToString("/") {
                String.format(Locale.US, "%.1f", it)
            })
        sb.append('\n')
        val feats = mutableListOf<String>()
        if (caps.hasFlash) feats += "flash"
        if (caps.hasOis) feats += "OIS"
        if (caps.manualSensor) feats += "manual sensor (Night)"
        if (caps.rawCapable) feats += "RAW capable"
        if (caps.hdrScene) feats += "HDR scene"
        if (caps.highSpeedMaxFps > 60) feats += "slo-mo ${caps.highSpeedMaxFps}fps"
        if (caps.ultraHighRes) feats += "ultra-high-res sensor"
        sb.append(if (feats.isEmpty()) "No flash / OIS / manual sensor reported"
                  else feats.joinToString(" · "))
        return sb.toString()
    }
}

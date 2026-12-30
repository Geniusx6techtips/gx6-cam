// Lens GX6 — GX design system tokens + view factories (native Views,
// no third-party app libraries).
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
//
// v1.5 professional polish: tokens now map 1:1 to the GX Design System
// (black surfaces, GX red for identity/action, GX green for
// alive/healthy/go, violet as the Lens GX6 icon accent only). The
// viewfinder HUD is dark-first in both appearances — it sits over the
// live preview — while sheets, cards and dialogs follow the chosen
// appearance (System / Dark / Light, see Settings → Appearance).
// res/values/colors.xml mirrors the dark tokens the theme needs before
// Kotlin runs; keep the two in sync.
package com.geniusx6.gx6cam.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

object Gx {
    /** True when the light palette is applied (sheets/cards/dialogs). */
    var light: Boolean = false
        private set

    object Color {
        // Surfaces (dark defaults; applyPalette remaps for light).
        var bg = 0xFF070A12.toInt()              // surface-0 gx-black
        var bgDeep = 0xFF070A12.toInt()
        var surface = 0xFF11161F.toInt()         // surface-2 cards
        var surface1 = 0xFF0D1219.toInt()        // surface-1 bars/sheets
        var surfaceElevated = 0xFF1A2230.toInt() // surface-3 pressed/selected
        var surfacePressed = 0xFF1A2230.toInt()
        /** Translucent HUD glass over the preview — always dark. */
        val glass = 0xB80D1219.toInt()
        var glassPanel = 0xF70D1219.toInt()      // sheet panel
        var chip = 0xFF1A2230.toInt()
        var chipActive = 0xFF15803D.toInt()      // green-strong, white text AA
        var border = 0xFF232D3D.toInt()          // stroke
        var borderStrong = 0xFF334155.toInt()    // stroke-strong

        // Brand — fixed in both appearances.
        val brandRed = 0xFFE8262D.toInt()        // gx-red identity/large
        val brandRedStrong = 0xFFD81F26.toInt()  // primary button fill (AA)
        val brandRedDark = 0xFFB91C1C.toInt()
        val brandRedBright = 0xFFFF3B30.toInt()  // red text on black / danger
        val brandGreen = 0xFF22C55E.toInt()      // healthy/go on black
        val brandGreenBright = 0xFF22C55E.toInt()
        val brandGreenStrong = 0xFF15803D.toInt()
        val brandGreenDark = 0xFF166534.toInt()
        /** Lens GX6 icon accent — identity touches only, never status. */
        val camViolet = 0xFFA78BFA.toInt()

        var textPrimary = 0xFFF2F5F9.toInt()
        var textSecondary = 0xFFA8B3C2.toInt()
        var textMuted = 0xFF7C8798.toInt()       // text-tertiary, hints only
        var warning = 0xFFFACC15.toInt()
        var info = 0xFF38BDF8.toInt()
        var success = 0xFF22C55E.toInt()
        var danger = 0xFFFF3B30.toInt()
        val onAccent = 0xFFFFFFFF.toInt()
        /** HUD text over preview — always light on dark glass. */
        val hudText = 0xFFF2F5F9.toInt()
        val hudTextDim = 0xB3F2F5F9.toInt()
        val hudStroke = 0x33FFFFFF
    }

    object Radius {
        const val sm = 8
        const val md = 12
        const val lg = 16
        const val xl = 24
        const val pill = 999
    }

    /** 4dp base grid (GX Design System §4). */
    object Space {
        const val xs = 4
        const val sm = 8
        const val md = 12
        const val lg = 16
        const val xl = 20
        const val xxl = 24
        const val huge = 32
    }

    /** Type scale (GX Design System §3). Never below 12sp. */
    object Type {
        const val display = 34f
        const val headline = 24f
        const val title = 20f
        const val bodyLarge = 17f
        const val body = 15f
        const val bodySmall = 13f
        const val label = 13f
        const val caption = 12f
    }

    /** Motion (GX Design System §10): ease-out in, no bounce. */
    object Motion {
        const val pressMs = 120L
        const val sheetMs = 200L
        const val screenMs = 320L
    }

    /**
     * Apply the dark or light token set. Called once in onCreate
     * before any view is built; changing appearance recreates the
     * activity so every surface is rebuilt from the new tokens.
     */
    fun applyPalette(lightMode: Boolean) {
        light = lightMode
        if (lightMode) {
            Color.bg = 0xFFF7F8FA.toInt()
            Color.bgDeep = 0xFFF7F8FA.toInt()
            Color.surface = 0xFFFFFFFF.toInt()
            Color.surface1 = 0xFFFFFFFF.toInt()
            Color.surfaceElevated = 0xFFEEF1F5.toInt()
            Color.surfacePressed = 0xFFE2E8F0.toInt()
            Color.glassPanel = 0xFFFFFFFF.toInt()
            Color.chip = 0xFFEEF1F5.toInt()
            Color.chipActive = 0xFF166534.toInt()
            Color.border = 0xFFD9DEE7.toInt()
            Color.borderStrong = 0xFFB6C0D1.toInt()
            Color.textPrimary = 0xFF111827.toInt()
            Color.textSecondary = 0xFF475569.toInt()
            Color.textMuted = 0xFF64748B.toInt()
            Color.warning = 0xFF92400E.toInt()
            Color.info = 0xFF0369A1.toInt()
            Color.success = 0xFF15803D.toInt()
            Color.danger = 0xFFB91C1C.toInt()
        } else {
            Color.bg = 0xFF070A12.toInt()
            Color.bgDeep = 0xFF070A12.toInt()
            Color.surface = 0xFF11161F.toInt()
            Color.surface1 = 0xFF0D1219.toInt()
            Color.surfaceElevated = 0xFF1A2230.toInt()
            Color.surfacePressed = 0xFF1A2230.toInt()
            Color.glassPanel = 0xF70D1219.toInt()
            Color.chip = 0xFF1A2230.toInt()
            Color.chipActive = 0xFF15803D.toInt()
            Color.border = 0xFF232D3D.toInt()
            Color.borderStrong = 0xFF334155.toInt()
            Color.textPrimary = 0xFFF2F5F9.toInt()
            Color.textSecondary = 0xFFA8B3C2.toInt()
            Color.textMuted = 0xFF7C8798.toInt()
            Color.warning = 0xFFFACC15.toInt()
            Color.info = 0xFF38BDF8.toInt()
            Color.success = 0xFF22C55E.toInt()
            Color.danger = 0xFFFF3B30.toInt()
        }
    }

    /** Resolve System/Dark/Light preference against the device theme. */
    fun resolveLight(appearance: String, uiMode: Int): Boolean = when (appearance) {
        "light" -> true
        "dark" -> false
        else -> (uiMode and Configuration.UI_MODE_NIGHT_MASK) !=
            Configuration.UI_MODE_NIGHT_YES
    }
}

fun Context.dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

fun Context.dpF(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

/** Rounded-rect background with optional hairline stroke. */
fun Context.rounded(fill: Int, radiusDp: Int, stroke: Int? = null, strokeDp: Int = 1): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dpF(radiusDp.toFloat())
        setColor(fill)
        if (stroke != null) setStroke(dp(strokeDp), stroke)
    }

/** True when the user turned system animations off (reduce motion). */
fun Context.reduceMotion(): Boolean = try {
    Settings.Global.getFloat(contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (_: Exception) { false }

/** Subtle entry: fade + 8dp rise, 200ms. Instant under reduce-motion. */
fun View.animateIn() {
    if (context.reduceMotion()) {
        alpha = 1f; translationY = 0f; return
    }
    alpha = 0f
    translationY = context.dpF(8f)
    animate().alpha(1f).translationY(0f)
        .setDuration(Gx.Motion.sheetMs)
        .setInterpolator(android.view.animation.DecelerateInterpolator())
        .start()
}

/** Fade out, then GONE. Instant under reduce-motion. */
fun View.animateOutGone() {
    if (context.reduceMotion()) {
        visibility = View.GONE; alpha = 1f; return
    }
    animate().alpha(0f).setDuration(Gx.Motion.pressMs)
        .withEndAction { visibility = View.GONE; alpha = 1f }
        .start()
}

/**
 * Press feedback (scale 0.98, GX §8.1) without stealing the click:
 * the touch listener never consumes the event.
 */
fun <T : View> T.pressFeedback(): T {
    if (context.reduceMotion()) return this
    setOnTouchListener { v, event ->
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN ->
                v.animate().scaleX(0.98f).scaleY(0.98f)
                    .setDuration(Gx.Motion.pressMs).start()
            android.view.MotionEvent.ACTION_UP,
            android.view.MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(Gx.Motion.pressMs).start()
        }
        false
    }
    return this
}

fun Context.label(
    text: String,
    sizeSp: Float = Gx.Type.body,
    color: Int = Gx.Color.textPrimary,
    bold: Boolean = false,
    gravity: Int = Gravity.CENTER
): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    this.gravity = gravity
    typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    includeFontPadding = false
}

/** Section label: 13sp/600, +0.4 tracking, uppercase (GX §3 Label). */
fun Context.sectionLabel(text: String): TextView =
    label(text.uppercase(), Gx.Type.label, Gx.Color.success, bold = true,
        gravity = Gravity.START).apply {
        letterSpacing = 0.04f
        setPadding(0, dp(Gx.Space.xxl), 0, dp(Gx.Space.sm))
        if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
    }

/** Card: surface-2, 1dp stroke, radius-l, 16dp padding (GX §8.3). */
fun Context.card(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Gx.Color.surface, Gx.Radius.lg, Gx.Color.border)
    setPadding(dp(Gx.Space.lg), dp(Gx.Space.lg), dp(Gx.Space.lg), dp(Gx.Space.lg))
}

/** Bottom-sheet drag handle: 36×4dp, stroke-strong (GX §8.6). */
fun Context.dragHandle(): View = View(this).apply {
    background = rounded(Gx.Color.borderStrong, Gx.Radius.pill)
    layoutParams = LinearLayout.LayoutParams(dp(36), dp(4)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        bottomMargin = dp(Gx.Space.md)
    }
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
}

/** Pill/chip background that visibly presses. */
fun Context.chipBackground(active: Boolean): StateListDrawable {
    val normal = rounded(
        if (active) Gx.Color.chipActive else Gx.Color.chip,
        Gx.Radius.pill,
        if (active) Gx.Color.chipActive else Gx.Color.border
    )
    val pressed = rounded(Gx.Color.surfacePressed, Gx.Radius.pill, Gx.Color.borderStrong)
    return StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_pressed), pressed)
        addState(intArrayOf(), normal)
    }
}

/**
 * Tappable pill used for flash / grid / WB / settings choices.
 * Minimum 48dp touch target (GX §11); selected state is exposed to
 * screen readers, never colour alone.
 */
fun Context.chip(text: String, active: Boolean = false, onClick: () -> Unit): TextView =
    label(text, Gx.Type.bodySmall,
        if (active) Gx.Color.onAccent else Gx.Color.textPrimary, bold = active).apply {
        background = chipBackground(active)
        setPadding(dp(Gx.Space.lg), dp(Gx.Space.md), dp(Gx.Space.lg), dp(Gx.Space.md))
        minHeight = dp(48)
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        isSelected = active
        contentDescription = text + if (active) ", selected" else ""
        setOnClickListener { onClick() }
        pressFeedback()
    }

/** Restyle an existing chip in place (avoids rebuilding the HUD). */
fun TextView.setChipState(active: Boolean) {
    background = context.chipBackground(active)
    setTextColor(if (active) Gx.Color.onAccent else Gx.Color.textPrimary)
    typeface = if (active) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    isSelected = active
}

/**
 * The one primary action per screen: gx-red-strong fill, white
 * 16sp/700, 52dp tall, radius-m (GX §8.1).
 */
fun Context.primaryButton(text: String, onClick: () -> Unit): TextView =
    label(text, 16f, Gx.Color.onAccent, bold = true).apply {
        val normal = rounded(Gx.Color.brandRedStrong, Gx.Radius.md)
        val pressed = rounded(Gx.Color.brandRedDark, Gx.Radius.md)
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
        setPadding(dp(Gx.Space.xl), dp(Gx.Space.md), dp(Gx.Space.xl), dp(Gx.Space.md))
        minHeight = dp(52)
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        contentDescription = text
        setOnClickListener { onClick() }
        pressFeedback()
    }

/** Secondary action: surface-3 + stroke, 48dp, radius-m (GX §8.1). */
fun Context.secondaryButton(text: String, onClick: () -> Unit): TextView =
    label(text, Gx.Type.body, Gx.Color.textPrimary, bold = true).apply {
        val normal = rounded(Gx.Color.surfaceElevated, Gx.Radius.md, Gx.Color.border)
        val pressed = rounded(Gx.Color.surfacePressed, Gx.Radius.md, Gx.Color.borderStrong)
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
        setPadding(dp(Gx.Space.xl), dp(Gx.Space.md), dp(Gx.Space.xl), dp(Gx.Space.md))
        minHeight = dp(48)
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        contentDescription = text
        setOnClickListener { onClick() }
        pressFeedback()
    }

/**
 * Honest state card (GX §9): icon/glyph + title + one plain line +
 * optional action. Used for loading, empty and error — never a blank
 * screen, never a spinner with no words.
 */
fun Context.stateCard(
    glyph: String,
    title: String,
    body: String,
    actionLabel: String? = null,
    loading: Boolean = false,
    error: Boolean = false,
    onAction: (() -> Unit)? = null
): LinearLayout {
    val box = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
    if (loading) {
        box.addView(ProgressBar(this).apply {
            indeterminateTintList =
                android.content.res.ColorStateList.valueOf(Gx.Color.success)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            contentDescription = title
        })
    } else {
        box.addView(label(glyph, 28f,
            if (error) Gx.Color.danger else Gx.Color.textMuted, bold = true))
    }
    box.addView(label(title, Gx.Type.bodyLarge, Gx.Color.textPrimary, bold = true)
        .apply { setPadding(0, dp(Gx.Space.md), 0, 0) })
    box.addView(label(body, Gx.Type.bodySmall, Gx.Color.textSecondary).apply {
        setPadding(0, dp(Gx.Space.sm), 0, 0)
        setLineSpacing(0f, 1.3f)
    })
    if (actionLabel != null && onAction != null) {
        box.addView(primaryButton(actionLabel, onAction).apply {
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.topMargin = dp(Gx.Space.lg)
            layoutParams = lp
        })
    }
    return box
}

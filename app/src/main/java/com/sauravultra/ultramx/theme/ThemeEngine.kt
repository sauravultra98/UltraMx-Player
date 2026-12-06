package com.sauravultra.ultramx.theme

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.sauravultra.ultramx.data.AccentPreset
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.PreferencesManager
import com.sauravultra.ultramx.data.ThemeBrightness

data class ThemePalette(
    val designStyle: DesignStyle,
    val isDark: Boolean,
    val isAmoled: Boolean,
    val accent: AccentPreset,
    val background: Int,
    val backgroundAccentTop: Int,
    val surface: Int,
    val surfaceElevated: Int,
    val surfaceGlass: Int,
    val strokeColor: Int,
    val primary: Int,
    val secondary: Int,
    val primaryContainer: Int,
    val onPrimary: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val cornerRadiusDp: Float
) {
    val isFluid: Boolean get() = designStyle == DesignStyle.COLOROS_17_FLUID
}

object ThemeEngine {

    fun resolvePalette(context: Context, prefs: PreferencesManager): ThemePalette {
        val style = prefs.designStyle
        val brightness = prefs.themeBrightness
        val accent = prefs.accentPreset
        val customHex = prefs.customAccentHex

        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val isDark = when (brightness) {
            ThemeBrightness.SYSTEM -> systemDark
            ThemeBrightness.LIGHT -> false
            ThemeBrightness.DARK, ThemeBrightness.AMOLED -> true
        }
        val isAmoled = brightness == ThemeBrightness.AMOLED

        val primary = if (customHex != 0) customHex else accent.primaryHex
        val secondary = if (customHex != 0) {
            ColorUtils.blendARGB(customHex, Color.WHITE, 0.28f)
        } else {
            accent.secondaryHex
        }
        val primaryContainer = if (customHex != 0) {
            if (isDark) ColorUtils.blendARGB(customHex, Color.BLACK, 0.65f)
            else ColorUtils.blendARGB(customHex, Color.WHITE, 0.80f)
        } else {
            if (isDark) accent.containerDarkHex else accent.containerLightHex
        }

        val bg = when {
            isAmoled -> Color.BLACK
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#080D16")
            isDark -> Color.parseColor("#0F131A")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#ECF3FB")
            else -> Color.parseColor("#F1F5FA")
        }

        val bgTop = if (style == DesignStyle.COLOROS_17_FLUID) {
            ColorUtils.blendARGB(bg, primary, if (isDark) 0.16f else 0.12f)
        } else {
            bg
        }

        val surface = when {
            isAmoled -> Color.parseColor("#0D1017")
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#131B2B")
            isDark -> Color.parseColor("#181E28")
            else -> Color.parseColor("#FFFFFF")
        }

        val surfaceElevated = when {
            isAmoled -> Color.parseColor("#151A24")
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#1C273D")
            isDark -> Color.parseColor("#222A38")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#F4F8FF")
            else -> Color.parseColor("#E6ECF5")
        }

        val surfaceGlass = if (style == DesignStyle.COLOROS_17_FLUID) {
            if (isDark) {
                ColorUtils.setAlphaComponent(surfaceElevated, 204)
            } else {
                ColorUtils.setAlphaComponent(Color.WHITE, 218)
            }
        } else {
            surface
        }

        val strokeColor = if (style == DesignStyle.COLOROS_17_FLUID) {
            if (isDark) Color.parseColor("#38FFFFFF") else Color.parseColor("#B8FFFFFF")
        } else {
            if (isDark) Color.parseColor("#1AFFFFFF") else Color.parseColor("#180F172A")
        }

        val textPrimary = if (isDark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val textSecondary = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val cornerDp = if (style == DesignStyle.COLOROS_17_FLUID) 24f else 16f

        return ThemePalette(
            designStyle = style,
            isDark = isDark,
            isAmoled = isAmoled,
            accent = accent,
            background = bg,
            backgroundAccentTop = bgTop,
            surface = surface,
            surfaceElevated = surfaceElevated,
            surfaceGlass = surfaceGlass,
            strokeColor = strokeColor,
            primary = primary,
            secondary = secondary,
            primaryContainer = primaryContainer,
            onPrimary = Color.WHITE,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            cornerRadiusDp = cornerDp
        )
    }

    fun applyRootBackground(view: View, palette: ThemePalette) {
        if (palette.isFluid) {
            view.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(palette.backgroundAccentTop, palette.background, palette.background)
            )
        } else {
            view.setBackgroundColor(palette.background)
        }
    }

    fun applyDualToneGlassHeader(
        view: View,
        palette: ThemePalette,
        enabled: Boolean,
        window: android.view.Window? = null
    ) {
        val d = view.resources.displayMetrics.density
        if (window != null) {
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightStatusBars = !palette.isDark
        }

        if (!enabled) {
            view.background = null
            view.setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
            view.elevation = 0f
            @Suppress("DEPRECATION")
            window?.statusBarColor = palette.background
            return
        }

        // Rich dual-tone glass card blending two distinct harmonious tones so light mode never looks plain white
        val toneA: Int
        val toneB: Int
        val stroke: Int
        if (palette.isDark) {
            toneA = ColorUtils.blendARGB(palette.surfaceElevated, palette.primary, 0.34f)
            toneB = ColorUtils.blendARGB(palette.surface, palette.secondary, 0.22f)
            stroke = ColorUtils.setAlphaComponent(palette.secondary, 110)
        } else {
            toneA = ColorUtils.blendARGB(palette.primaryContainer, palette.primary, 0.30f)
            toneB = ColorUtils.blendARGB(Color.parseColor("#E2E8F0"), palette.secondary, 0.28f)
            stroke = ColorUtils.setAlphaComponent(palette.primary, 95)
        }

        @Suppress("DEPRECATION")
        window?.statusBarColor = toneA

        val radiusPx = (if (palette.isFluid) 24f else 20f) * d
        val gradient = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(toneA, toneB)
        ).apply {
            cornerRadius = radiusPx
            setStroke((1.2f * d).toInt().coerceAtLeast(1), stroke)
        }
        view.background = gradient
        view.setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
        view.elevation = if (palette.isFluid) 0f else 3f * d
    }

    fun applyCardSurface(
        view: View,
        palette: ThemePalette,
        cornerDp: Float = palette.cornerRadiusDp,
        elevated: Boolean = false,
        clickableRipple: Boolean = true,
        showBorder: Boolean = true
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val fill = if (palette.isFluid) {
            if (elevated) palette.surfaceGlass else ColorUtils.setAlphaComponent(palette.surface, if (palette.isDark) 215 else 235)
        } else {
            if (elevated) palette.surfaceElevated else palette.surface
        }

        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fill)
            if (showBorder) {
                val strokePx = if (palette.isFluid) (1.1f * density).toInt() else (0.9f * density).toInt()
                setStroke(strokePx.coerceAtLeast(1), palette.strokeColor)
            }
        }

        if (clickableRipple) {
            val rippleColor = ColorUtils.setAlphaComponent(palette.primary, 40)
            val mask = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(Color.WHITE)
            }
            view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), bgDrawable, mask)
        } else {
            view.background = bgDrawable
        }

        view.elevation = if (palette.isFluid) 0f else if (elevated) 5f * density else 2f * density
    }

    fun applyPillSurface(
        view: View,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Float = 999f,
        rippleTint: Int = Color.WHITE
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerDp * density
        val bgDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke((1f * density).toInt().coerceAtLeast(1), strokeColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }
        view.background = RippleDrawable(
            ColorStateList.valueOf(ColorUtils.setAlphaComponent(rippleTint, 50)),
            bgDrawable,
            mask
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    fun attachSpringTouch(view: View, enabled: Boolean) {
        if (!enabled) {
            view.setOnTouchListener(null)
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    animateScale(v, 0.96f, SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_NO_BOUNCY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    animateScale(v, 1.0f, SpringForce.STIFFNESS_LOW, SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
                }
            }
            false
        }
    }

    private fun animateScale(view: View, target: Float, stiffness: Float, damping: Float) {
        SpringAnimation(view, DynamicAnimation.SCALE_X, target).apply {
            spring.stiffness = stiffness
            spring.dampingRatio = damping
            start()
        }
        SpringAnimation(view, DynamicAnimation.SCALE_Y, target).apply {
            spring.stiffness = stiffness
            spring.dampingRatio = damping
            start()
        }
    }

    fun showStyledDialog(
        context: Context,
        palette: ThemePalette,
        title: String,
        bodyView: View,
        positiveText: String = "Done",
        onPositive: (() -> Unit)? = null,
        neutralText: String? = null,
        onNeutral: (() -> Unit)? = null,
        negativeText: String? = null
    ): androidx.appcompat.app.AlertDialog {
        val d = context.resources.displayMetrics.density
        val container = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (14 * d).toInt())
        }
        applyCardSurface(container, palette, cornerDp = 24f, elevated = true, clickableRipple = false)

        val titleTv = android.widget.TextView(context).apply {
            text = title
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(0, 0, 0, (10 * d).toInt())
        }
        container.addView(titleTv)

        val scroll = android.widget.ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { weight = 1f }
            addView(bodyView)
        }
        container.addView(scroll)

        val btnRow = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, (14 * d).toInt(), 0, 0)
        }

        val dialog = androidx.appcompat.app.AlertDialog.Builder(context)
            .setView(container)
            .create()

        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))

        fun addActionBtn(label: String, isPrimary: Boolean, onClick: () -> Unit) {
            val btn = android.widget.TextView(context).apply {
                text = label
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = android.view.Gravity.CENTER
                setPadding((16 * d).toInt(), (9 * d).toInt(), (16 * d).toInt(), (9 * d).toInt())
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = (8 * d).toInt() }
                if (isPrimary) {
                    setTextColor(Color.WHITE)
                    applyPillSurface(this, palette.primary, palette.primary, 999f)
                } else {
                    setTextColor(palette.primary)
                    applyPillSurface(
                        this,
                        ColorUtils.setAlphaComponent(palette.primary, 28),
                        ColorUtils.setAlphaComponent(palette.primary, 70),
                        999f,
                        palette.primary
                    )
                }
                setOnClickListener { onClick() }
            }
            btnRow.addView(btn)
        }

        if (negativeText != null) {
            addActionBtn(negativeText, false) { dialog.dismiss() }
        }
        if (neutralText != null) {
            addActionBtn(neutralText, false) {
                dialog.dismiss()
                onNeutral?.invoke()
            }
        }
        addActionBtn(positiveText, true) {
            onPositive?.invoke()
            dialog.dismiss()
        }

        container.addView(btnRow)
        dialog.show()
        return dialog
    }
}

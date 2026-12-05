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

        val systemDark = (context.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

        val isDark = when (brightness) {
            ThemeBrightness.SYSTEM -> systemDark
            ThemeBrightness.LIGHT -> false
            ThemeBrightness.DARK, ThemeBrightness.AMOLED -> true
        }
        val isAmoled = brightness == ThemeBrightness.AMOLED

        val primary = accent.primaryHex
        val secondary = accent.secondaryHex
        val primaryContainer = if (isDark) accent.containerDarkHex else accent.containerLightHex

        val bg = when {
            isAmoled -> Color.BLACK
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#080D16")
            isDark -> Color.parseColor("#0F131A")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#EFF5FC")
            else -> Color.parseColor("#F7F9FC")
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
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#FFFFFF")
            else -> Color.parseColor("#FFFFFF")
        }

        val surfaceElevated = when {
            isAmoled -> Color.parseColor("#151A24")
            isDark && style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#1C273D")
            isDark -> Color.parseColor("#222A38")
            style == DesignStyle.COLOROS_17_FLUID -> Color.parseColor("#F5F9FF")
            else -> Color.parseColor("#EEF2F8")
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
            if (isDark) Color.parseColor("#38FFFFFF") else Color.parseColor("#AAFFFFFF")
        } else {
            if (isDark) Color.parseColor("#1AFFFFFF") else Color.parseColor("#140F172A")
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

    fun applyCardSurface(
        view: View,
        palette: ThemePalette,
        cornerDp: Float = palette.cornerRadiusDp,
        elevated: Boolean = false,
        clickableRipple: Boolean = true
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
            val strokePx = if (palette.isFluid) (1.1f * density).toInt() else (0.7f * density).toInt()
            setStroke(strokePx.coerceAtLeast(1), palette.strokeColor)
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

        view.elevation = if (palette.isFluid) 0f else if (elevated) 4f * density else 1.5f * density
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
}

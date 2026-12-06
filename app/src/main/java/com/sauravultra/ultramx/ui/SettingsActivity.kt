package com.sauravultra.ultramx.ui

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import com.sauravultra.ultramx.BuildConfig
import com.sauravultra.ultramx.UltraMxApp
import com.sauravultra.ultramx.data.AccentPreset
import com.sauravultra.ultramx.data.DecoderMode
import com.sauravultra.ultramx.data.DesignStyle
import com.sauravultra.ultramx.data.ThemeBrightness
import com.sauravultra.ultramx.databinding.ActivitySettingsBinding
import com.sauravultra.ultramx.theme.ColorPickerDialogHelper
import com.sauravultra.ultramx.theme.ThemeEngine
import com.sauravultra.ultramx.theme.ThemePalette

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private val prefs get() = UltraMxApp.instance.prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnSettingsBack.setOnClickListener { finish() }

        b.optFluidDesign.setOnClickListener {
            prefs.designStyle = DesignStyle.COLOROS_17_FLUID
            refreshThemeUi()
        }
        b.optMaterialDesign.setOnClickListener {
            prefs.designStyle = DesignStyle.MATERIAL_3
            refreshThemeUi()
        }

        b.btnCustomColor.setOnClickListener {
            ColorPickerDialogHelper.showThemeColorDialog(this, prefs) {
                refreshThemeUi()
            }
        }

        b.switchDualToneHeader.isChecked = prefs.dualToneHeaderEnabled
        b.switchDualToneHeader.setOnCheckedChangeListener { _, checked ->
            prefs.dualToneHeaderEnabled = checked
        }

        b.switchShowProMeta.isChecked = prefs.showVideoProMeta
        b.switchShowProMeta.setOnCheckedChangeListener { _, checked ->
            prefs.showVideoProMeta = checked
        }

        b.switchAutoResume.isChecked = prefs.autoResume
        b.switchAutoResume.setOnCheckedChangeListener { _, checked -> prefs.autoResume = checked }

        b.switchAutoPlayNext.isChecked = prefs.autoPlayNext
        b.switchAutoPlayNext.setOnCheckedChangeListener { _, checked -> prefs.autoPlayNext = checked }

        b.switchGestures.isChecked = prefs.gesturesEnabled
        b.switchGestures.setOnCheckedChangeListener { _, checked -> prefs.gesturesEnabled = checked }

        b.switchBackgroundPlay.isChecked = prefs.backgroundPlay
        b.switchBackgroundPlay.setOnCheckedChangeListener { _, checked -> prefs.backgroundPlay = checked }

        b.switchAutoOta.isChecked = prefs.autoCheckOta
        b.switchAutoOta.setOnCheckedChangeListener { _, checked -> prefs.autoCheckOta = checked }

        b.tvCurrentVersion.text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
        b.btnCheckOtaNow.setOnClickListener {
            OtaBottomSheet(this).show()
        }

        refreshThemeUi()
    }

    private fun refreshThemeUi() {
        val palette = ThemeEngine.resolvePalette(this, prefs)
        ThemeEngine.applyRootBackground(b.settingsRoot, palette)

        b.btnSettingsBack.setColorFilter(palette.textPrimary)
        b.tvSettingsTitle.setTextColor(palette.textPrimary)

        listOf(b.cardThemeStudio, b.cardPlaybackPrefs, b.cardOta).forEach {
            ThemeEngine.applyCardSurface(it, palette, clickableRipple = false)
        }

        b.tvThemeSectionTitle.setTextColor(palette.textPrimary)
        b.tvThemeSectionSub.setTextColor(palette.textSecondary)
        b.tvBrightnessLabel.setTextColor(palette.textPrimary)
        b.tvAccentLabel.setTextColor(palette.textPrimary)
        b.tvFolderStyleLabel.setTextColor(palette.textPrimary)
        b.tvPlaybackSectionTitle.setTextColor(palette.textPrimary)
        b.tvDecoderLabel.setTextColor(palette.textPrimary)
        b.tvDoubleTapLabel.setTextColor(palette.textPrimary)
        b.tvOtaSectionTitle.setTextColor(palette.textPrimary)
        b.tvCurrentVersion.setTextColor(palette.textSecondary)
        b.btnCustomColor.setTextColor(palette.primary)

        listOf(
            b.switchDualToneHeader,
            b.switchShowProMeta,
            b.switchAutoResume,
            b.switchAutoPlayNext,
            b.switchGestures,
            b.switchBackgroundPlay,
            b.switchAutoOta
        ).forEach { it.setTextColor(palette.textPrimary) }

        b.switchDualToneHeader.isChecked = prefs.dualToneHeaderEnabled
        b.switchShowProMeta.isChecked = prefs.showVideoProMeta
        b.btnCheckOtaNow.setBackgroundColor(palette.primary)

        styleDesignOption(b.optFluidDesign, b.tvOptFluidTitle, b.tvOptFluidSub, palette.isFluid, palette)
        styleDesignOption(b.optMaterialDesign, b.tvOptMaterialTitle, b.tvOptMaterialSub, !palette.isFluid, palette)

        buildBrightnessChips(palette)
        buildAccentChips(palette)
        buildFolderStyleChips(palette)
        buildDecoderChips(palette)
        buildDoubleTapChips(palette)
    }

    private fun buildFolderStyleChips(palette: ThemePalette) {
        b.folderStyleRow.removeAllViews()
        com.sauravultra.ultramx.data.FolderCardStyle.entries.forEach { style ->
            val selected = prefs.folderCardStyle == style
            val chip = makeOptionChip(style.label, selected, palette, matchWeight = true) {
                prefs.folderCardStyle = style
                buildFolderStyleChips(palette)
            }
            b.folderStyleRow.addView(chip)
        }
    }

    private fun styleDesignOption(
        box: LinearLayout,
        title: TextView,
        sub: TextView,
        selected: Boolean,
        palette: ThemePalette
    ) {
        val fill = if (selected) palette.primaryContainer else palette.surfaceElevated
        val stroke = if (selected) palette.primary else palette.strokeColor
        ThemeEngine.applyPillSurface(box, fill, stroke, cornerDp = 18f, rippleTint = palette.primary)
        ThemeEngine.attachSpringTouch(box, palette.isFluid)
        title.setTextColor(if (selected) palette.primary else palette.textPrimary)
        sub.setTextColor(palette.textSecondary)
    }

    private fun buildBrightnessChips(palette: ThemePalette) {
        b.brightnessRow.removeAllViews()
        ThemeBrightness.entries.forEach { mode ->
            val selected = prefs.themeBrightness == mode
            val chip = makeOptionChip(mode.label, selected, palette) {
                prefs.themeBrightness = mode
                UltraMxApp.instance.applyNightMode(mode)
                refreshThemeUi()
            }
            b.brightnessRow.addView(chip)
        }
    }

    private fun buildAccentChips(palette: ThemePalette) {
        b.accentRow.removeAllViews()
        val d = resources.displayMetrics.density
        AccentPreset.entries.forEach { preset ->
            val selected = prefs.customAccentHex == 0 && prefs.accentPreset == preset
            val dot = TextView(this).apply {
                val size = (38 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (10 * d).toInt()
                }
                gravity = Gravity.CENTER
                text = if (selected) "✓" else ""
                textSize = 14f
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.primaryHex)
                    if (selected) {
                        setStroke((2.5f * d).toInt(), palette.textPrimary)
                    } else {
                        setStroke((1f * d).toInt(), ColorUtils.setAlphaComponent(Color.WHITE, 90))
                    }
                }
                setOnClickListener {
                    prefs.accentPreset = preset
                    prefs.customAccentHex = 0
                    refreshThemeUi()
                }
            }
            b.accentRow.addView(dot)
        }
    }

    private fun buildDecoderChips(palette: ThemePalette) {
        b.decoderRow.removeAllViews()
        DecoderMode.entries.forEach { mode ->
            val selected = prefs.decoderMode == mode
            val chip = makeOptionChip(mode.badge, selected, palette, matchWeight = true) {
                prefs.decoderMode = mode
                buildDecoderChips(palette)
            }
            b.decoderRow.addView(chip)
        }
    }

    private fun buildDoubleTapChips(palette: ThemePalette) {
        b.doubleTapRow.removeAllViews()
        listOf(5, 10, 15, 30).forEach { sec ->
            val selected = prefs.doubleTapSeekSec == sec
            val chip = makeOptionChip("${sec}s", selected, palette, matchWeight = true) {
                prefs.doubleTapSeekSec = sec
                buildDoubleTapChips(palette)
            }
            b.doubleTapRow.addView(chip)
        }
    }

    private fun makeOptionChip(
        label: String,
        selected: Boolean,
        palette: ThemePalette,
        customColor: Int? = null,
        matchWeight: Boolean = false,
        onClick: () -> Unit
    ): TextView {
        val d = resources.displayMetrics.density
        return TextView(this).apply {
            text = label
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
            val params = if (matchWeight) {
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            } else {
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            }
            params.marginEnd = (8 * d).toInt()
            layoutParams = params

            val activeColor = customColor ?: palette.primary
            val fill = if (selected) activeColor else ColorUtils.setAlphaComponent(palette.surfaceElevated, 230)
            val stroke = if (selected) activeColor else palette.strokeColor
            ThemeEngine.applyPillSurface(this, fill, stroke, cornerDp = 999f, rippleTint = activeColor)
            ThemeEngine.attachSpringTouch(this, palette.isFluid)
            setTextColor(if (selected) Color.WHITE else palette.textPrimary)
            setOnClickListener { onClick() }
        }
    }
}

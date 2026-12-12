package com.marketwidget.rates

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.ContextThemeWrapper
import com.google.android.material.slider.Slider
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.TickVisibilityMode
import java.text.NumberFormat
import kotlin.math.roundToInt

class AppearanceSettingsActivity : Activity() {
    private var draft = 0
    private var draftStyle = WidgetAppearance.Style.MATERIAL
    private var draftBlur = GlassBlurSettings.DEFAULT_STEPS
    private var draftTone = GlassPalette.Tone.LIGHT
    private var draftTint = 0
    private var serviceStatus: TextView? = null
    private var livePreview: GlassAppearancePreview? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (intent.hasExtra(SCOPE)) {
            val id = intent.getIntExtra(SCOPE, GLOBAL)
            val target = WidgetAppearance.targets(this).firstOrNull { it.id == id }
            if (id != GLOBAL && target == null) { finish(); return }
            draft = state?.getInt("draft") ?: WidgetAppearance.effective(this, target?.id)
            draftStyle = state?.getString("style")?.let { name -> WidgetAppearance.Style.entries.firstOrNull { it.name == name } }
                ?: WidgetAppearance.style(this, target?.id)
            draftBlur = state?.getInt("blur") ?: WidgetAppearance.blur(this, target?.id)
            draftTone = state?.getString("glass_tone")?.let { name -> GlassPalette.Tone.entries.firstOrNull { it.name == name } }
                ?: WidgetAppearance.glassTone(this)
            draftTint = state?.getInt("glass_tint") ?: WidgetAppearance.glassTint(this)
            editor(target)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!intent.hasExtra(SCOPE)) overview()
        else {
            serviceStatus?.text = serviceText()
            livePreview?.update(draftStyle, draft, draftBlur, draftTone, draftTint)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("draft", draft)
        outState.putString("style", draftStyle.name)
        outState.putInt("blur", draftBlur)
        outState.putString("glass_tone",draftTone.name)
        outState.putInt("glass_tint",draftTint)
        super.onSaveInstanceState(outState)
    }

    private fun open(id: Int) = startActivity(Intent(this, AppearanceSettingsActivity::class.java).putExtra(SCOPE, id))
    private fun percent(value: Int) = getString(R.string.appearance_percent, value)
    private fun blurPercent(value: Int) = getString(R.string.glass_blur_percent, NumberFormat.getNumberInstance().format(value / 2.0))
    private fun styleName(style: WidgetAppearance.Style) = getString(if (style == WidgetAppearance.Style.GLASS) R.string.glass_style_glass else R.string.glass_style_material)
    private fun serviceText() = getString(if (ClockGlass.active) R.string.glass_service_active else R.string.glass_service_inactive)
    private fun serviceRow(root: LinearLayout): TextView = SettingsUi.preference(this, root, R.string.glass_blur_service, serviceText(),
        icon = R.drawable.ic_appearance_accessibility) {
        startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
    private fun summary(id: Int? = null): String {
        val style = WidgetAppearance.style(this, id)
        val amount = if (style == WidgetAppearance.Style.GLASS) blurPercent(WidgetAppearance.blur(this, id)) else percent(WidgetAppearance.effective(this, id))
        return styleName(style) + " · " + amount
    }

    private fun overview() {
        val root = SettingsUi.screen(this, getString(R.string.appearance_title))
        SettingsUi.preference(this, root, R.string.appearance_global, summary(), summarySp = 13f,
            icon = R.drawable.ic_category_transparency) { open(GLOBAL) }
        root.addView(SettingsUi.label(this, getString(R.string.appearance_instances), 19f, true))
        val targets = WidgetAppearance.targets(this)
        if (targets.isEmpty()) root.addView(SettingsUi.label(this, getString(R.string.appearance_no_widgets), 15f))
        val group = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(group, LinearLayout.LayoutParams(-1, -2))
        for (target in targets) {
            val inherits = WidgetAppearance.override(this, target.id) == null && WidgetAppearance.styleOverride(this, target.id) == null &&
                WidgetAppearance.blurOverride(this, target.id) == null
            val icon = when (target.provider) {
                RatesWidgetProvider::class.java.name -> R.drawable.ic_category_rates
                FocusWidgetProvider::class.java.name -> R.drawable.ic_category_rates_plus
                ClockWidgetProvider::class.java.name, DiscsWidgetProvider::class.java.name,
                AnalogClockWidgetProvider::class.java.name -> R.drawable.ic_category_clock
                WeatherWidgetProvider::class.java.name -> R.drawable.weather_partly
                else -> R.drawable.ic_search_magnifier
            }
            // Disambiguate otherwise identical instances without displaying technical IDs.
            val duplicates = targets.filter { it.title == target.title && it.detail == target.detail }
            val detail = if (duplicates.size > 1)
                listOf(target.detail, getString(R.string.appearance_instance_number, duplicates.indexOf(target) + 1)).filter { it.isNotBlank() }.joinToString(" · ")
                else target.detail
            val subtitle = if (inherits) detail else listOf(detail, summary(target.id)).filter { it.isNotBlank() }.joinToString("\n")
            SettingsUi.preference(this, group, target.title, subtitle, summarySp = 13f, icon = icon) { open(target.id) }
        }
        SettingsUi.groupRows(this, group)
        root.addView(View(this), LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 16)))
        serviceRow(root)
        // The capture/privacy explanation remains in the Glass editor.
        if (!ClockGlass.active) root.addView(SettingsUi.label(this, getString(R.string.glass_service_inline), 13f))
    }

    private fun editor(target: WidgetAppearance.Target?) {
        val title = if (target == null) getString(R.string.appearance_global) else getString(target.title)
        val root = SettingsUi.screen(this, title)
        if (target != null && target.detail.isNotBlank()) root.addView(SettingsUi.label(this, target.detail, 15f))
        val dp = { value: Int -> SettingsUi.dp(this, value) }

        lateinit var styleCards: AppearanceStyleCards
        lateinit var glassControls: LinearLayout
        lateinit var materialControls: LinearLayout
        lateinit var glassHelp: LinearLayout
        val toneControls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun update() {
            val glass = draftStyle == WidgetAppearance.Style.GLASS
            styleCards.select(draftStyle)
            glassControls.visibility = if (glass) View.VISIBLE else View.GONE
            glassHelp.visibility = if (glass) View.VISIBLE else View.GONE
            toneControls.visibility = if (glass && target == null) View.VISIBLE else View.GONE
            materialControls.visibility = if (glass) View.GONE else View.VISIBLE
            livePreview?.update(draftStyle, draft, draftBlur, draftTone, draftTint)
        }
        root.addView(SettingsUi.label(this, getString(R.string.glass_style_label), 19f, true))
        styleCards = AppearanceStyleCards(this, draftStyle) { style ->
            draftStyle = style
            update()
        }
        root.addView(styleCards, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })

        val preview = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(24).toFloat() }
            clipToOutline = true
        }
        val previewTarget = target ?: WidgetAppearance.targets(this).let { targets ->
            targets.firstOrNull { WidgetAppearance.styleOverride(this, it.id) == null } ?: targets.firstOrNull()
        }
        if (target == null && previewTarget != null) root.addView(SettingsUi.label(this,
            getString(R.string.appearance_preview_example, getString(previewTarget.title), previewTarget.detail), 13f))
        val rendered = AppearancePreview.create(this, previewTarget, preview)
        val maxWidth = (resources.configuration.screenWidthDp - 44 - 48).coerceAtLeast(72)
        val scale = minOf(1f, maxWidth / rendered.size.width, 280f / rendered.size.height)
        rendered.view.scaleX = scale
        rendered.view.scaleY = scale
        preview.addView(rendered.view, FrameLayout.LayoutParams(dp(rendered.size.width.toInt().coerceAtLeast(1)),
            dp(rendered.size.height.toInt().coerceAtLeast(1)), Gravity.CENTER))
        root.addView(preview, LinearLayout.LayoutParams(-1, dp((rendered.size.height * scale).toInt() + 24)))
        val showsWallpaper = WallpaperPreviewBackdrop.install(this, root, preview, dp(24).toFloat())
        if (!showsWallpaper) (preview.background as GradientDrawable).setColor(getColor(R.color.settings_outline))
        val caption = SettingsUi.label(this, "", 13f)
        root.addView(caption)
        val excluded = if (previewTarget?.provider == SearchPlusProvider::class.java.name)
            SearchWidgets.glassExcluded(SearchWidgets.style(this,requireNotNull(previewTarget).id)) else emptySet()
        livePreview = GlassAppearancePreview(this, preview, rendered, scale, caption, showsWallpaper, excluded)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(controls, LinearLayout.LayoutParams(-1, -2))
        materialControls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        glassControls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        controls.addView(materialControls)
        controls.addView(glassControls)
        fun slider(from: Float, to: Float, step: Float, initial: Float, label: Int, description: () -> String): Slider =
            Slider(ContextThemeWrapper(this, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)).apply {
                valueFrom = from; valueTo = to; stepSize = step; value = initial
                labelBehavior = LabelFormatter.LABEL_GONE
                tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
                contentDescription = getString(label)
                stateDescription = description()
                trackActiveTintList = ColorStateList.valueOf(getColor(R.color.settings_primary))
                trackInactiveTintList = ColorStateList.valueOf(getColor(R.color.settings_outline))
                thumbTintList = ColorStateList.valueOf(getColor(R.color.settings_primary))
                trackHeight = dp(12)
                minimumHeight = dp(48)
            }
        fun valueWithReset(parent: LinearLayout, value: TextView, slider: Slider, defaultValue: Float,
                           label: Int, defaultText: String, onCard: Boolean = false) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(SettingsUi.label(this, getString(label), 17f, true).apply {
                setPadding(0, 0, 0, 0)
                isAccessibilityHeading = true
            }, LinearLayout.LayoutParams(0, -2, 1f))
            value.setPadding(dp(6), 0, dp(4), 0)
            row.addView(value, LinearLayout.LayoutParams(-2, -2))
            val reset = android.widget.ImageButton(this).apply {
                setImageResource(R.drawable.ic_slider_reset)
                imageTintList = ColorStateList.valueOf(getColor(R.color.settings_on_surface))
                scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                val circle = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(getColor(if (onCard) R.color.settings_selected else R.color.settings_card))
                }
                background = android.graphics.drawable.InsetDrawable(
                    android.graphics.drawable.RippleDrawable(
                        ColorStateList.valueOf(getColor(R.color.settings_outline)), circle, null), dp(4))
                val pad = dp(12)
                setPadding(pad, pad, pad, pad)
                contentDescription = getString(R.string.appearance_reset_value, getString(label), defaultText)
                tooltipText = contentDescription
                setOnClickListener { slider.value = defaultValue }
            }
            row.addView(reset, LinearLayout.LayoutParams(dp(48), dp(48)))
            parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        }
        val materialValue = SettingsUi.label(this, percent(draft), 17f, true)
        val materialSlider = slider(0f, 100f, 5f, draft.toFloat(), R.string.appearance_transparency) { percent(draft) }
        valueWithReset(materialControls, materialValue, materialSlider, 0f, R.string.appearance_transparency, percent(0))
        materialControls.addView(materialSlider, LinearLayout.LayoutParams(-1, dp(52)))
        materialSlider.addOnChangeListener { bar, selected, _ ->
            draft = selected.toInt(); materialValue.text = percent(draft); bar.stateDescription = percent(draft)
            livePreview?.update(draftStyle, draft, draftBlur, draftTone, draftTint)
        }
        materialControls.addView(SettingsUi.label(this, getString(if (showsWallpaper) R.string.appearance_contrast_hint else R.string.appearance_contrast_fallback), 13f))
        val sliderCards = AppearanceSliderCards(this, includeTint = target == null)
        glassControls.addView(sliderCards, LinearLayout.LayoutParams(-1, -2))
        val blurParent = sliderCards.blurCard
        val blurValue = SettingsUi.label(this, blurPercent(draftBlur), 17f, true)
        val blurSlider = slider(0f, 10f, .5f, draftBlur / 2f, R.string.glass_blur_label) { blurPercent(draftBlur) }
        valueWithReset(blurParent, blurValue, blurSlider, GlassBlurSettings.DEFAULT_STEPS / 2f,
            R.string.glass_blur_label, blurPercent(GlassBlurSettings.DEFAULT_STEPS), onCard = true)
        blurParent.addView(blurSlider, LinearLayout.LayoutParams(-1, dp(52)))
        blurSlider.addOnChangeListener { bar, selected, _ ->
            draftBlur = GlassBlurSettings.normalize((selected * 2).roundToInt())
            blurValue.text = blurPercent(draftBlur); bar.stateDescription = blurPercent(draftBlur)
            livePreview?.update(draftStyle, draft, draftBlur, draftTone, draftTint)
        }
        if (target == null) {
            root.addView(toneControls, LinearLayout.LayoutParams(-1, -2))
            toneControls.addView(SettingsUi.label(this,getString(R.string.glass_tone_title),19f,true))
            val themed = ContextThemeWrapper(this,com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)
            val group = com.google.android.material.button.MaterialButtonToggleGroup(themed).apply {
                isSingleSelection = true
                isSelectionRequired = true
            }
            val choices = GlassPalette.Tone.entries.map { tone ->
                com.google.android.material.button.MaterialButton(themed,null,com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    id = View.generateViewId()
                    text = getString(if (tone == GlassPalette.Tone.LIGHT) R.string.glass_tone_light else R.string.glass_tone_dark)
                    isCheckable = true
                    isAllCaps = false
                    typeface = resources.getFont(R.font.google_sans)
                    minimumHeight = dp(48)
                    val states = arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf())
                    backgroundTintList = ColorStateList(states,intArrayOf(
                        getColor(R.color.settings_primary),getColor(R.color.settings_surface)))
                    setTextColor(ColorStateList(states,intArrayOf(
                        getColor(R.color.settings_on_primary),getColor(R.color.settings_on_surface))))
                    strokeColor = ColorStateList.valueOf(getColor(R.color.settings_on_surface_variant))
                    group.addView(this,LinearLayout.LayoutParams(0,-2,1f))
                }
            }
            group.check(choices[draftTone.ordinal].id)
            group.addOnButtonCheckedListener { _, checkedId, checked ->
                if (checked) {
                    val index = choices.indexOfFirst { it.id == checkedId }
                    if (index >= 0) {
                        draftTone = GlassPalette.Tone.entries[index]
                        livePreview?.update(draftStyle,draft,draftBlur,draftTone,draftTint)
                    }
                }
            }
            toneControls.addView(group,LinearLayout.LayoutParams(-1,-2))
            toneControls.addView(SettingsUi.label(this,getString(R.string.glass_tone_hint),13f))
            val tintValue = SettingsUi.label(this, percent(draftTint), 17f, true)
            val tintSlider = slider(0f, GlassTint.MAX_PERCENT.toFloat(), GlassTint.STEP.toFloat(),
                draftTint.toFloat(), R.string.glass_tint_label) { percent(draftTint) }
            val tintParent = requireNotNull(sliderCards.tintCard)
            valueWithReset(tintParent, tintValue, tintSlider, 0f, R.string.glass_tint_label, percent(0), onCard = true)
            tintParent.addView(tintSlider, LinearLayout.LayoutParams(-1, dp(52)))
            tintSlider.addOnChangeListener { bar, selected, _ ->
                draftTint = GlassTint.normalize(selected.toInt())
                tintValue.text = percent(draftTint)
                bar.stateDescription = percent(draftTint)
                livePreview?.update(draftStyle, draft, draftBlur, draftTone, draftTint)
            }
            toneControls.addView(SettingsUi.label(this,getString(R.string.glass_tint_hint),13f))
        }
        glassHelp = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(glassHelp,LinearLayout.LayoutParams(-1,-2))
        glassHelp.addView(SettingsUi.label(this, getString(R.string.glass_style_hint), 13f))
        serviceStatus = serviceRow(glassHelp)
        glassHelp.addView(SettingsUi.label(this, getString(R.string.glass_service_inline), 13f))
        SettingsUi.pinAction(this, root, SettingsUi.button(this, R.string.appearance_apply) {
            if (target == null) {
                WidgetAppearance.saveDefault(this, draft)
                WidgetAppearance.saveGlassTone(this,draftTone)
                WidgetAppearance.saveGlassTint(this,draftTint)
            } else WidgetAppearance.saveOverride(this, target.id, draft)
            WidgetAppearance.saveStyle(this, target?.id, draftStyle, draftBlur)
            WidgetAppearance.refresh(this, target?.id, includeOverrides = true)
            finish()
        })
        if (target != null) {
            root.addView(SettingsUi.button(this, R.string.appearance_use_global) {
                WidgetAppearance.saveOverride(this, target.id, null)
                WidgetAppearance.inheritStyle(this, target.id)
                WidgetAppearance.refresh(this, target.id)
                finish()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
        update()
    }

    override fun onDestroy() {
        livePreview?.close()
        livePreview = null
        super.onDestroy()
    }

    companion object {
        private const val SCOPE = "appearance_scope"
        private const val GLOBAL = 0
    }
}

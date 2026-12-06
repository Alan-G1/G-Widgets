package com.marketwidget.rates

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.view.ContextThemeWrapper
import com.google.android.material.slider.Slider
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.TickVisibilityMode

class AppearanceSettingsActivity : Activity() {
    private var draft = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (intent.hasExtra(SCOPE)) {
            val id = intent.getIntExtra(SCOPE, GLOBAL)
            val target = WidgetAppearance.targets(this).firstOrNull { it.id == id }
            if (id != GLOBAL && target == null) { finish(); return }
            draft = state?.getInt("draft") ?: WidgetAppearance.effective(this, target?.id)
            editor(target)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!intent.hasExtra(SCOPE)) overview()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("draft", draft)
        super.onSaveInstanceState(outState)
    }

    private fun open(id: Int) = startActivity(Intent(this, AppearanceSettingsActivity::class.java).putExtra(SCOPE, id))
    private fun percent(value: Int) = getString(R.string.appearance_percent, value)

    private fun overview() {
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.appearance_title), 28f, true))
        root.addView(SettingsUi.label(this, getString(R.string.appearance_summary), 15f))
        SettingsUi.preference(this, root, R.string.appearance_global,
            percent(WidgetAppearance.default(this)), summarySp = 13f) { open(GLOBAL) }
        root.addView(SettingsUi.label(this, getString(R.string.appearance_instances), 19f, true))
        val targets = WidgetAppearance.targets(this)
        if (targets.isEmpty()) root.addView(SettingsUi.label(this, getString(R.string.appearance_no_widgets), 15f))
        for (target in targets) {
            val own = WidgetAppearance.override(this, target.id)
            val state = if (own == null) getString(R.string.appearance_inherits, percent(WidgetAppearance.default(this)))
                else percent(own)
            val detail = "${target.detail} · #${target.id}\n$state"
            SettingsUi.preference(this, root, target.title, detail, summarySp = 13f) { open(target.id) }
        }
    }

    private fun editor(target: WidgetAppearance.Target?) {
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.appearance_title), 28f, true))
        val title = if (target == null) getString(R.string.appearance_global)
            else getString(target.title) + " · " + target.detail + " · #" + target.id
        root.addView(SettingsUi.label(this, title, 17f, true))
        root.addView(SettingsUi.label(this, getString(R.string.appearance_background_only), 15f))

        val dp = { value: Int -> SettingsUi.dp(this, value) }
        val preview = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(24).toFloat()
            }
            clipToOutline = true
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        val previewTarget = target ?: WidgetAppearance.targets(this).let { targets ->
            targets.firstOrNull { WidgetAppearance.override(this, it.id) == null } ?: targets.firstOrNull()
        }
        if (target == null && previewTarget != null) {
            root.addView(SettingsUi.label(this, getString(R.string.appearance_preview_example,
                getString(previewTarget.title), previewTarget.detail), 13f))
        }
        val rendered = AppearancePreview.create(this, previewTarget, preview)
        val maxWidth = (resources.configuration.screenWidthDp - 44 - 48).coerceAtLeast(72)
        val scale = minOf(1f, maxWidth / rendered.size.width, 320f / rendered.size.height)
        preview.setPadding(0, 0, 0, 0)
        rendered.view.scaleX = scale
        rendered.view.scaleY = scale
        preview.addView(rendered.view, FrameLayout.LayoutParams(
            dp(rendered.size.width.toInt().coerceAtLeast(1)),
            dp(rendered.size.height.toInt().coerceAtLeast(1)), Gravity.CENTER))
        root.addView(preview, LinearLayout.LayoutParams(-1,
            dp((rendered.size.height * scale).toInt() + 40)))
        val showsWallpaper = WallpaperPreviewBackdrop.install(this, root, preview, dp(24).toFloat())
        if (!showsWallpaper) (preview.background as GradientDrawable).setColor(getColor(R.color.widget_divider))
        rendered.background.backgroundTintList = WidgetAppearance.tint(this, draft)
        val value = SettingsUi.label(this, percent(draft), 20f, true)
        root.addView(value)
        val slider = Slider(ContextThemeWrapper(this, com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar)).apply {
            valueFrom = 0f
            valueTo = 100f
            stepSize = 5f
            this.value = draft.toFloat()
            labelBehavior = LabelFormatter.LABEL_GONE
            tickVisibilityMode = TickVisibilityMode.TICK_VISIBILITY_HIDDEN
            contentDescription = getString(R.string.appearance_transparency)
            trackActiveTintList = ColorStateList.valueOf(getColor(R.color.widget_button_bg))
            trackInactiveTintList = ColorStateList.valueOf(getColor(R.color.widget_divider))
            thumbTintList = ColorStateList.valueOf(getColor(R.color.widget_button_bg))
            trackHeight = dp(12)
            minimumHeight = dp(48)
        }
        root.addView(slider, LinearLayout.LayoutParams(-1, dp(64)))
        slider.addOnChangeListener { bar, selected, _ ->
            draft = selected.toInt()
            value.text = percent(draft)
            bar.stateDescription = percent(draft)
            rendered.background.backgroundTintList = WidgetAppearance.tint(this@AppearanceSettingsActivity, draft)
        }
        slider.stateDescription = percent(draft)
        root.addView(SettingsUi.label(this, getString(if (showsWallpaper) R.string.appearance_contrast_hint
            else R.string.appearance_contrast_fallback), 13f))
        root.addView(SettingsUi.button(this, R.string.appearance_apply) {
            if (target == null) WidgetAppearance.saveDefault(this, draft)
            else WidgetAppearance.saveOverride(this, target.id, draft)
            WidgetAppearance.refresh(this, target?.id)
            finish()
        }, LinearLayout.LayoutParams(-1, -2))
        if (target != null) {
            root.addView(SettingsUi.button(this, R.string.appearance_use_global) {
                WidgetAppearance.saveOverride(this, target.id, null)
                WidgetAppearance.refresh(this, target.id)
                finish()
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    companion object {
        private const val SCOPE = "appearance_scope"
        private const val GLOBAL = 0
    }
}

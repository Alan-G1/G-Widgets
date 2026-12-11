package com.marketwidget.rates

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.ClipData
import android.view.DragEvent
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.ImageButton
import android.widget.Button
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast

class RatesSettingsActivity : Activity() {
    private var widgetId: Int? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,
            android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID)
        if (intent.hasExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID)) {
            if (requested !in RatesPreferences.ids(this)) {
                setResult(RESULT_CANCELED)
                finish()
                return
            }
            widgetId = requested
            setResult(RESULT_OK, android.content.Intent().putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, requested))
        }
        // Preserve old selections before the defaults screen can change them.
        RatesPreferences.ids(this).forEach { RatesPreferences.prefs(this, it) }
        setContentView(R.layout.activity_main)
        val root = requireViewById<View>(R.id.main_root)
        val left = root.paddingLeft
        val top = root.paddingTop
        val right = root.paddingRight
        val bottom = root.paddingBottom
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.statusBars() or
                WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
            view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
            insets
        }
        root.requestApplyInsets()
        requireViewById<View>(R.id.rates_back).setOnClickListener { finish() }
        requireViewById<TextView>(R.id.rates_scope).setText(
            if (widgetId == null) R.string.rates_defaults_scope else R.string.rates_instance_scope)
        requireViewById<View>(R.id.rates_new_defaults).apply {
            visibility = if (widgetId != null) View.VISIBLE else View.GONE
            setOnClickListener { startActivity(settingsIntent(this@RatesSettingsActivity, null)) }
        }
        bindSelection()
        bindOrder()
        bindPeriod()
        bindSource()
        requireViewById<View>(R.id.refresh_now).setOnClickListener {
            RefreshScheduler.manualRefresh(this)
            Toast.makeText(this, R.string.rates_refresh_started, Toast.LENGTH_SHORT).show()
        }


    }

    /** Defaults are only a template; do not unnecessarily refresh installed widgets. */
    private fun applyInstanceChange(refresh: Boolean) {
        val id = widgetId ?: return
        WidgetRenderer.update(this, AppWidgetManager.getInstance(this), intArrayOf(id))
        if (refresh) RefreshScheduler.refreshNow(this, replace = true)
    }

    private fun bindSource() {
        val group = requireViewById<LinearLayout>(R.id.rates_source_buttons)
        val hint = requireViewById<TextView>(R.id.rates_source_hint)
        val font = resources.getFont(R.font.google_sans)
        val buttons = FiatSource.entries.associateWith { source ->
            Button(this).apply {
                text = getString(source.label)
                textSize = 14f
                typeface = Typeface.create(font, 500, false)
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                elevation = 0f
                stateListAnimator = null
                group.addView(this, LinearLayout.LayoutParams(0, SettingsUi.dp(this@RatesSettingsActivity, 48), 1f).apply {
                    marginEnd = SettingsUi.dp(this@RatesSettingsActivity, 4)
                })
            }
        }
        fun paint() {
            val selected = RatesPreferences.source(this, widgetId)
            for ((source, button) in buttons) {
                button.isSelected = source == selected
                button.setBackgroundResource(if (button.isSelected) R.drawable.bg_settings_selected else R.drawable.bg_settings_card)
                button.setTextColor(getColor(R.color.settings_on_surface))
            }
            hint.setText(if (selected == FiatSource.MOEX) R.string.rates_source_moex_hint else R.string.rates_period_hint)
        }
        for ((source, button) in buttons) button.setOnClickListener {
            if (source != RatesPreferences.source(this, widgetId)) {
                RatesPreferences.saveSource(this, source, widgetId)
                paint()
                applyInstanceChange(refresh = true)
            }
        }
        paint()
    }

    private fun bindPeriod() {
        val group = requireViewById<LinearLayout>(R.id.rates_period_buttons)
        val font = resources.getFont(R.font.google_sans)
        val buttons = RatePeriod.entries.associateWith { period ->
            Button(this).apply {
                text = getString(period.label)
                textSize = 12f
                typeface = Typeface.create(font, 500, false)
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(0, 0, 0, 0)
                elevation = 0f
                stateListAnimator = null
                group.addView(this, LinearLayout.LayoutParams(0, SettingsUi.dp(this@RatesSettingsActivity, 48), 1f).apply {
                    marginEnd = SettingsUi.dp(this@RatesSettingsActivity, 3)
                })
            }
        }
        fun paint() {
            val selected = RatesPreferences.period(this, widgetId)
            for ((period, button) in buttons) {
                button.isSelected = period == selected
                button.setBackgroundResource(if (button.isSelected) R.drawable.bg_settings_selected else R.drawable.bg_settings_card)
                button.setTextColor(getColor(R.color.settings_on_surface))
            }
        }
        for ((period, button) in buttons) button.setOnClickListener {
            if (period != RatesPreferences.period(this, widgetId)) {
                RatesPreferences.savePeriod(this, period, widgetId)
                paint()
                applyInstanceChange(refresh = true)
            }
        }
        paint()
    }

    private fun bindOrder() {
        val list = requireViewById<LinearLayout>(R.id.rates_order_list)
        val scroll = requireViewById<ScrollView>(R.id.main_root)
        val order = RatesPreferences.order(this, widgetId).toMutableList()
        val cards = RateInstrument.entries.associateWith { instrument ->
            val control = requireViewById<CompoundButton>(instrument.switchId)
            control.parent as LinearLayout
        }
        fun arrange() {
            list.removeAllViews()
            order.forEach { list.addView(cards.getValue(it)) }
        }
        fun move(from: RateInstrument, target: Int) {
            val index = order.indexOf(from)
            if (index == target || target !in order.indices) return
            order.removeAt(index)
            order.add(target, from)
            arrange()
            RatesPreferences.saveOrder(this, order, widgetId)
            applyInstanceChange(refresh = false)
        }
        // Keep scrolling while a dragged card is near the viewport edge.
        var scrollStep = 0
        val autoScroll = object : Runnable {
            override fun run() {
                if (scrollStep != 0) {
                    scroll.scrollBy(0, scrollStep)
                    scroll.postDelayed(this, 32)
                }
            }
        }
        fun stopScroll() {
            scrollStep = 0
            scroll.removeCallbacks(autoScroll)
        }
        fun scrollAt(card: View, y: Float) {
            val cardLocation = IntArray(2)
            val scrollLocation = IntArray(2)
            card.getLocationOnScreen(cardLocation)
            scroll.getLocationOnScreen(scrollLocation)
            val local = cardLocation[1] + y - scrollLocation[1]
            val edge = SettingsUi.dp(this, 80)
            val next = when {
                local < edge -> -SettingsUi.dp(this, 12)
                local > scroll.height - edge -> SettingsUi.dp(this, 12)
                else -> 0
            }
            if (next != scrollStep) {
                stopScroll()
                scrollStep = next
                if (next != 0) scroll.post(autoScroll)
            }
        }
        for ((instrument, card) in cards) {
            val handle = ImageButton(this).apply {
                setImageResource(R.drawable.ic_rates_drag)
                imageTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.settings_on_surface_variant))
                setBackgroundResource(android.R.color.transparent)
                contentDescription = getString(R.string.rates_reorder_item, instrument.pair)
                layoutParams = LinearLayout.LayoutParams(SettingsUi.dp(this@RatesSettingsActivity, 48), SettingsUi.dp(this@RatesSettingsActivity, 48))
                setOnLongClickListener {
                    card.startDragAndDrop(ClipData.newPlainText("rate", instrument.quoteKey),
                        View.DragShadowBuilder(card), instrument, 0)
                }
                // Tap is also an accessible way to move directly to any position.
                setOnClickListener {
                    val options = order.mapIndexed { i, item -> "${i + 1}. ${item.pair}" }.toTypedArray()
                    AlertDialog.Builder(this@RatesSettingsActivity)
                        .setTitle(R.string.rates_reorder_title)
                        .setItems(options) { _, position -> move(instrument, position) }.show()
                }
            }
            card.addView(handle)
            card.setOnDragListener { view, event ->
                val from = event.localState as? RateInstrument
                if (from == null) false else when (event.action) {
                    DragEvent.ACTION_DRAG_STARTED -> true
                    DragEvent.ACTION_DRAG_ENTERED -> { view.alpha = .65f; true }
                    DragEvent.ACTION_DRAG_LOCATION -> { scrollAt(view, event.y); true }
                    DragEvent.ACTION_DRAG_EXITED -> { view.alpha = 1f; stopScroll(); true }
                    DragEvent.ACTION_DROP -> {
                        view.alpha = 1f
                        stopScroll()
                        val target = order.indexOf(instrument)
                        // Reorder after drag dispatch has finished, preserving listeners and switches.
                        list.post { move(from, target) }
                        true
                    }
                    DragEvent.ACTION_DRAG_ENDED -> { view.alpha = 1f; stopScroll(); true }
                    else -> true
                }
            }
        }
        arrange()
    }

    private fun bindSelection() {
        val prefs = RatesPreferences.prefs(this, widgetId)
        val controls = RateInstrument.entries.associateWith { instrument ->
            requireViewById<CompoundButton>(instrument.switchId).apply {
                isChecked = prefs.getBoolean(instrument.showKey, instrument.defaultVisible)
            }
        }
        val count = requireViewById<TextView>(R.id.selection_count)
        fun updateCount() {
            count.text = getString(R.string.rates_selection_count, controls.values.count { it.isChecked }, controls.size)
        }
        updateCount()
        controls.forEach { (instrument, control) ->
            control.setOnCheckedChangeListener { button, checked ->
                if (controls.values.none { it.isChecked }) {
                    button.isChecked = true
                    Toast.makeText(this, R.string.rates_require_selection, Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putBoolean(instrument.showKey, checked).apply()
                    updateCount()
                    applyInstanceChange(refresh = checked)
                }
            }
        }
    }
    companion object {
        internal fun homeTargets(ids: IntArray): List<Int?> =
            if (ids.size <= 1) listOf(ids.singleOrNull()) else ids.sorted().map<Int, Int?> { it } + listOf(null)

        internal fun settingsIntent(activity: Activity, id: Int?): Intent =
            Intent(activity, RatesSettingsActivity::class.java).apply {
                if (id != null) putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            }

        internal fun openFromHome(activity: Activity) {
            val targets = homeTargets(RatesPreferences.ids(activity))
            if (targets.size == 1) {
                activity.startActivity(settingsIntent(activity, targets.single()))
                return
            }
            val choices = targets.map { id ->
                if (id == null) WeatherChoiceDialog.Option(activity.getString(R.string.rates_new_defaults))
                else {
                    val config = RatesPreferences.config(activity, id)
                    WeatherChoiceDialog.Option(
                        activity.getString(R.string.widget_name) + " · #" + id,
                        config.visible.joinToString(" · ") { it.name } + "\n" +
                            activity.getString(config.source.label) + " · " + activity.getString(config.period.label))
                }
            }
            WeatherChoiceDialog.show(activity, R.string.rates_choose_widget, choices, -1) { index ->
                activity.startActivity(settingsIntent(activity, targets[index]))
            }
        }
    }
}

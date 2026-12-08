package com.marketwidget.rates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout

class FocusConfigActivity : Activity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID
    private var draft = FocusConfig()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id !in FocusWidgets.ids(this)) { finish(); return }
        draft = if (state == null) FocusWidgets.config(this, id) else FocusConfig(
            FocusWidgets.instruments.find { it.name == state.getString("primary") } ?: RateInstrument.BTC,
            state.getStringArrayList("secondary").orEmpty().mapNotNull { name -> FocusWidgets.instruments.find { it.name == name } },
            RatePeriod.entries.find { it.name == state.getString("period") } ?: RatePeriod.WEEK
        ).normalized()
        screen()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("primary", draft.primary.name)
        outState.putStringArrayList("secondary", ArrayList(draft.secondary.map { it.name }))
        outState.putString("period", draft.period.name)
        super.onSaveInstanceState(outState)
    }
    private fun screen() {
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.focus_name), 28f, true))
        root.addView(SettingsUi.label(this, getString(R.string.focus_config_hint), 15f))
        fun gap(dp: Int = 8) = root.addView(android.view.View(this),
            LinearLayout.LayoutParams(-1, SettingsUi.dp(this, dp)))
        gap()
        SettingsUi.preference(this, root, R.string.focus_primary, draft.primary.pair, summarySp = 13f) {
            val choices = FocusWidgets.instruments
            WeatherChoiceDialog.show(this, R.string.focus_primary, choices.map { WeatherChoiceDialog.Option(it.pair, icon = FocusRenderer.logo(it), tintIcon = false) },
                choices.indexOf(draft.primary)) { index ->
                val selected = choices[index]
                draft = if (selected in draft.secondary) draft.promote(selected) else draft.copy(primary = selected).normalized()
                screen()
            }
        }
        gap()
        for (index in 0..1) {
            val title = if (index == 0) R.string.focus_secondary_one else R.string.focus_secondary_two
            val current = draft.secondary.getOrNull(index)
            SettingsUi.preference(this, root, title, current?.pair ?: getString(R.string.focus_none), summarySp = 13f) {
                val choices = listOf<RateInstrument?>(null) + FocusWidgets.instruments.filter {
                    it != draft.primary && (it == current || it !in draft.secondary)
                }
                WeatherChoiceDialog.show(this, title, choices.map {
                    WeatherChoiceDialog.Option(it?.pair ?: getString(R.string.focus_none),
                        icon = it?.let(FocusRenderer::logo), tintIcon = false)
                }, choices.indexOf(current)) { choice ->
                    val list = draft.secondary.toMutableList()
                    val chosen = choices[choice]
                    if (index < list.size) {
                        if (chosen == null) list.removeAt(index) else list[index] = chosen
                    } else if (chosen != null) list.add(chosen)
                    draft = draft.copy(secondary = list).normalized()
                    screen()
                }
            }
            gap()
        }
        SettingsUi.preference(this, root, R.string.focus_period, getString(draft.period.label), summarySp = 13f) {
            WeatherChoiceDialog.show(this, R.string.focus_period, RatePeriod.entries.map {
                WeatherChoiceDialog.Option(getString(it.label))
            }, draft.period.ordinal) { index -> draft = draft.copy(period = RatePeriod.entries[index]); screen() }
        }
        gap()
        root.addView(SettingsUi.label(this, getString(R.string.rates_crypto_request_hint), 14f))
        gap(12)
        root.addView(SettingsUi.button(this, R.string.appearance_apply) {
            FocusWidgets.save(this, id, draft)
            FocusWidgets.render(this, id)
            RefreshScheduler.schedulePeriodic(this)
            RefreshScheduler.refreshNow(this, replace = true)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            finish()
        }, LinearLayout.LayoutParams(-1, -2))
    }
    companion object {
        internal fun openFromHome(activity: Activity) {
            val ids = FocusWidgets.ids(activity).sorted()
            if (ids.isEmpty()) { WeatherChoiceDialog.showInfo(activity, R.string.focus_name, R.string.focus_add_hint); return }
            if (ids.size == 1) { activity.startActivity(FocusWidgets.settingsIntent(activity, ids.first())); return }
            WeatherChoiceDialog.show(activity, R.string.focus_name, ids.map { id ->
                WeatherChoiceDialog.Option(FocusWidgets.config(activity, id).primary.pair, "#$id")
            }, -1) { activity.startActivity(FocusWidgets.settingsIntent(activity, ids[it])) }
        }
    }
}

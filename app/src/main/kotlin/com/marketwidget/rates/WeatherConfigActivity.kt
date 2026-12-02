package com.marketwidget.rates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.Executors

class WeatherConfigActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    private lateinit var sourcePicker: WeatherSourcePicker

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setResult(RESULT_CANCELED)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID ||
            info?.provider?.className != WeatherWidgetProvider::class.java.name) {
            finish(); return
        }
        setContentView(R.layout.activity_weather_config)
        val root = findViewById<View>(R.id.weather_settings_root)
        val left = root.paddingLeft
        val top = root.paddingTop
        val right = root.paddingRight
        val bottom = root.paddingBottom
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
            insets
        }
        root.requestApplyInsets()
        findViewById<View>(R.id.weather_back).setOnClickListener { finish() }
        val query = findViewById<EditText>(R.id.weather_query)
        val search = findViewById<Button>(R.id.weather_search)
        val status = findViewById<TextView>(R.id.weather_search_status)
        val current = findViewById<TextView>(R.id.weather_current_city)
        val loading = findViewById<View>(R.id.weather_loading)
        val resultsTitle = findViewById<View>(R.id.weather_results_title)
        val results = findViewById<LinearLayout>(R.id.weather_results)
        val initialModel = if (state?.containsKey("draft_model") == true)
            state.getString("draft_model")?.let(WeatherSource::fromKey)
            else WeatherSourceSettings.override(this, widgetId)
        sourcePicker = WeatherSourcePicker(this, findViewById(R.id.weather_source_picker), initialModel, true)
        val save = findViewById<Button>(R.id.weather_save_source)
        WeatherWidgets.city(this, widgetId)?.let { city ->
            save.visibility = View.VISIBLE
            save.setOnClickListener { selectCity(city) }
            current.text = getString(R.string.weather_current_city, city.name)
            current.visibility = View.VISIBLE
        }
        findViewById<View>(R.id.weather_attribution).setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/en/license"))) }
            catch (_: ActivityNotFoundException) {}
        }
        search.setOnClickListener {
            val name = query.text.toString().trim()
            if (name.length !in 2..100) {
                status.setText(R.string.weather_search_invalid)
                return@setOnClickListener
            }
            getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(query.windowToken, 0)
            query.clearFocus()
            search.isEnabled = false
            query.isEnabled = false
            loading.visibility = View.VISIBLE
            results.removeAllViews()
            resultsTitle.visibility = View.GONE
            status.setText(R.string.weather_search_loading)
            executor.execute {
                val cities = try { WeatherApi.search(name, getString(R.string.app_content_language)) } catch (_: Exception) { null }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    search.isEnabled = true
                    query.isEnabled = true
                    loading.visibility = View.GONE
                    status.setText(when {
                        cities == null -> R.string.weather_search_failed
                        cities.isEmpty() -> R.string.weather_search_empty
                        else -> R.string.weather_search_select
                    })
                    if (!cities.isNullOrEmpty()) resultsTitle.visibility = View.VISIBLE
                    cities?.forEach { city ->
                        val row = layoutInflater.inflate(R.layout.item_weather_city, results, false)
                        row.findViewById<TextView>(R.id.city_result_name).text = city.name
                        val region = row.findViewById<TextView>(R.id.city_result_region)
                        region.text = city.label.removePrefix(city.name).trimStart(',', ' ')
                        region.visibility = if (region.text.isBlank()) View.GONE else View.VISIBLE
                        row.setOnClickListener { selectCity(city) }
                        results.addView(row)
                    }
                }
            }
        }
        query.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH && search.isEnabled) {
                search.performClick()
                true
            } else false
        }
    }

    private fun selectCity(city: WeatherCity) {
        WeatherWidgets.saveConfig(this, widgetId, city, sourcePicker.selected())
        WeatherWidgets.render(this, widgetId)
        WeatherWidgets.schedule(this)
        WeatherWidgets.refresh(this, replace = true)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::sourcePicker.isInitialized) outState.putString("draft_model", sourcePicker.selected()?.apiModel)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
}

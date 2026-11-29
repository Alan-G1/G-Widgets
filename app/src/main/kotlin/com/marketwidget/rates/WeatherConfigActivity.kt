package com.marketwidget.rates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors

class WeatherConfigActivity : Activity() {
    private val executor = Executors.newSingleThreadExecutor()
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setResult(RESULT_CANCELED)
        widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID ||
            info?.provider?.className != WeatherWidgetProvider::class.java.name) {
            finish(); return
        }
        val pad = (24 * resources.displayMetrics.density).toInt()
        val scroll = ScrollView(this).apply { setBackgroundColor(getColor(R.color.widget_bg)); fitsSystemWindows = true }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad,pad,pad,pad) }
        scroll.addView(content)
        setContentView(scroll)
        val title = TextView(this).apply {
            text = "G•Weather"; textSize = 28f; setTextColor(getColor(R.color.widget_text_primary))
        }
        content.addView(title)
        val query = EditText(this).apply {
            hint = "Название города"; isSingleLine = true
            setTextColor(getColor(R.color.widget_text_primary)); setHintTextColor(getColor(R.color.widget_text_secondary))
        }
        content.addView(query)
        val search = Button(this).apply { text = "Найти город" }
        content.addView(search)
        val status = TextView(this).apply {
            text = "Выбери город из результатов. Геолокация не требуется."
            setTextColor(getColor(R.color.widget_text_secondary))
        }
        content.addView(status)
        val attribution = TextView(this).apply {
            text = "Погодные данные: Open-Meteo (CC BY 4.0)"
            textSize = 12f
            setTextColor(getColor(R.color.widget_text_secondary))
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://open-meteo.com/")))
            }
        }
        content.addView(attribution)
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(results)
        search.setOnClickListener {
            val name = query.text.toString().trim()
            if (name.length !in 2..100) { status.text = "Введите название города"; return@setOnClickListener }
            search.isEnabled = false; results.removeAllViews(); status.text = "Поиск…"
            executor.execute {
                val cities = try { WeatherApi.search(name) } catch (_: Exception) { null }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    search.isEnabled = true
                    status.text = when {
                        cities == null -> "Не удалось выполнить поиск. Попробуйте ещё раз."
                        cities.isEmpty() -> "Город не найден"
                        else -> "Выберите город:"
                    }
                    cities?.forEach { city ->
                        results.addView(Button(this).apply {
                            text = city.label; isAllCaps = false
                            setOnClickListener {
                                WeatherWidgets.saveCity(this@WeatherConfigActivity, widgetId, city)
                                WeatherWidgets.render(this@WeatherConfigActivity, widgetId)
                                WeatherWidgets.schedule(this@WeatherConfigActivity)
                                WeatherWidgets.refresh(this@WeatherConfigActivity, replace = true)
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
                                finish()
                            }
                        })
                    }
                }
            }
        }
    }
    override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
}

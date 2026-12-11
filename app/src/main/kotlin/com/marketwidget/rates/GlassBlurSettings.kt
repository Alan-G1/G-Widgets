package com.marketwidget.rates

import android.content.Context

/** One step = 0.5 percentage point and one existing blur pass. */
internal object GlassBlurSettings {
    const val KEY = "blur_steps"
    const val DEFAULT_STEPS = 4
    const val MAX_STEPS = 20

    fun normalize(steps: Int) = steps.coerceIn(0, MAX_STEPS)
    fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences("clock_glass_settings", Context.MODE_PRIVATE)
    fun get(context: Context) = normalize(prefs(context).getInt(KEY, DEFAULT_STEPS))
    fun save(context: Context, steps: Int) {
        prefs(context).edit().putInt(KEY, normalize(steps)).apply()
    }
}

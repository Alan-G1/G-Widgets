package com.marketwidget.rates

import android.content.Context
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log

/** Observe resolved Monet colors, not wallpaper contents or the user's overlay settings. */
internal object WidgetPaletteMonitor {
    private val handler = Handler(Looper.getMainLooper())
    private var observer: ContentObserver? = null
    private var lastSignature: String? = null
    private var queued = false
    private const val PREFS = "widget_system_palette"
    private const val KEY = "signature_v1"

    // Include all dynamic families used by Material and Glass, and both
    // foreground/background shades. Store no wallpaper or overlay metadata.
    private val palette = intArrayOf(
        android.R.color.system_accent1_100, android.R.color.system_accent1_200,
        android.R.color.system_accent1_300, android.R.color.system_accent1_700,
        android.R.color.system_accent1_800, android.R.color.system_accent1_900,
        android.R.color.system_accent2_50, android.R.color.system_accent2_100,
        android.R.color.system_accent2_200, android.R.color.system_accent2_300,
        android.R.color.system_accent2_600, android.R.color.system_accent2_700,
        android.R.color.system_accent2_800, android.R.color.system_accent2_900,
        android.R.color.system_accent3_200, android.R.color.system_accent3_700,
        android.R.color.system_neutral1_50, android.R.color.system_neutral1_900,
        android.R.color.system_neutral2_200, android.R.color.system_neutral2_700,
        android.R.color.system_neutral2_800
    )

    internal fun signature(nightMode: Int, colors: IntArray): String =
        (nightMode and Configuration.UI_MODE_NIGHT_MASK).toString() + ":" +
            colors.joinToString(",") { it.toString(16) }

    internal fun signature(context: Context): String =
        signature(context.resources.configuration.uiMode, palette.map { context.getColor(it) }.toIntArray())

    fun start(context: Context) {
        val app = context.applicationContext
        lastSignature = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (observer == null) {
            val listener = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    configurationChanged(app)
                }
            }
            // AOSP Monet selection is applied asynchronously after this notification.
            // No read of the setting value and no special permission is required.
            runCatching {
                app.contentResolver.registerContentObserver(
                    Settings.Secure.getUriFor("theme_customization_overlay_packages"), false, listener)
            }.onSuccess { observer = listener }
        }
        checkSoon(app)
    }

    fun configurationChanged(context: Context) {
        val app = context.applicationContext
        checkSoon(app)
        // The overlay may arrive after the initial configuration callback.
        handler.removeCallbacksAndMessages(followUpToken)
        handler.postAtTime({ checkSoon(app) }, followUpToken,
            android.os.SystemClock.uptimeMillis() + 1000L)
    }

    private val followUpToken = Any()

    fun checkSoon(context: Context) {
        if (queued) return
        val app = context.applicationContext
        queued = true
        handler.postDelayed({
            queued = false
            refreshIfChanged(app)
        }, 200L)
    }

    private fun refreshIfChanged(context: Context) {
        val current = signature(context)
        if (current == lastSignature) return
        val targets = WidgetAppearance.targets(context)
        var success = true
        // Independent instances and both styles must update. Refresh only
        // cached data; Glass textures are retained and recolored, not captured.
        for (target in targets) {
            try {
                WidgetAppearance.refresh(context, target.id)
            } catch (failure: RuntimeException) {
                success = false
                Log.w("WidgetPalette", "Could not recolor widget " + target.id, failure)
            }
        }
        if (success) {
            lastSignature = current
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, current).apply()
        }
    }
}

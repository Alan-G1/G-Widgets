package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews

/** Android 12+ exact-size RemoteViews; legacy min/max options for launchers without size lists. */
internal object AdaptiveWidgetViews {
    @Suppress("DEPRECATION")
    internal fun sizes(options: Bundle?, fallback: SizeF): List<SizeF> {
        val reported = if (Build.VERSION.SDK_INT >= 33) {
            options?.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        } else {
            options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        }
        val exact = reported.orEmpty().filter {
            it.width.isFinite() && it.height.isFinite() && it.width > 0 && it.height > 0
        }.distinct()
        val sizes = if (exact.isNotEmpty()) exact else {
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0
            val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
            if (minW > 0 && minH > 0) listOf(
                SizeF(minW.toFloat(), maxOf(minH, maxH).toFloat()),
                SizeF(maxOf(minW, maxW).toFloat(), minH.toFloat())
            ).distinct() else listOf(fallback)
        }
        // RemoteViews supports at most 16 size variants. Normally launchers report 1–4.
        val limited = if (sizes.size <= 16) sizes else {
            val sorted = sizes.sortedBy { it.width * it.height }
            (0..15).map { sorted[it * (sorted.size - 1) / 15] }
        }
        return limited
    }

    fun build(options: Bundle?, fallback: SizeF, factory: (SizeF) -> RemoteViews): RemoteViews {
        val limited = sizes(options, fallback)
        return if (limited.size == 1) factory(limited.first()) else RemoteViews(limited.associateWith(factory))
    }
}

package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle

/** Dedicated square provider; existing Discs on older providers remain supported. */
class DiscsWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            AnalogClockViews.render(context, manager, id, manager.getAppWidgetOptions(id),
                forcedFace = AnalogFace.DISCS)
        }
        DiscUpdates.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        AnalogClockViews.render(context, manager, id, newOptions ?: manager.getAppWidgetOptions(id),
            forcedFace = AnalogFace.DISCS)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetTapApp.delete(context, ids)
        WidgetAppearance.delete(context, ids)
        AnalogClockViews.delete(context, ids)
        super.onDeleted(context, ids)
        DiscUpdates.schedule(context)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetTapApp.restore(context, oldIds, newIds)
        WidgetAppearance.restore(context, oldIds, newIds)
        super.onRestored(context, oldIds, newIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        DiscUpdates.schedule(context)
    }
}

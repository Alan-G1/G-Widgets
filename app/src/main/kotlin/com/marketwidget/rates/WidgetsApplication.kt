package com.marketwidget.rates

import android.app.Application
import android.content.res.Configuration

class WidgetsApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        WidgetPaletteMonitor.start(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetPaletteMonitor.configurationChanged(this)
    }
}

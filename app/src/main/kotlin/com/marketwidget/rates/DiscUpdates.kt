package com.marketwidget.rates

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId

internal object DiscUpdates {
    const val TICK = "com.marketwidget.rates.UPDATE_DIGIT_DISCS"
    const val RECHECK = "com.marketwidget.rates.RECHECK_CLOCK_FONT"
    private const val MINUTE = 60_000L

    private var listening = false
    private val clockTick = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = System.currentTimeMillis()
            refresh(context, if (intent.action == Intent.ACTION_TIME_TICK) now - now % MINUTE else 0L)
        }
    }

    // Without exact-alarm access, use the system minute tick while the process is resident.
    // The pending inexact alarm below survives process death and restores the current positions.
    private fun listenWhileRunning(context: Context, enabled: Boolean) {
        if (listening == enabled) return
        val app = context.applicationContext
        if (enabled) {
            app.registerReceiver(clockTick, IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_SCREEN_ON) })
        } else app.unregisterReceiver(clockTick)
        listening = enabled
    }

    private fun ids(context: Context, manager: AppWidgetManager): List<Int> =
        (manager.getAppWidgetIds(ComponentName(context, AnalogClockWidgetProvider::class.java)) +
            manager.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))).filter {
            AnalogClockViews.face(context, it) == AnalogFace.DISCS
        } + manager.getAppWidgetIds(ComponentName(context, DiscsWidgetProvider::class.java)).toList()

    fun schedule(context: Context) {
        val now = System.currentTimeMillis()
        val next = (now / MINUTE + 1) * MINUTE
        val tick = PendingIntent.getBroadcast(context, 0,
            Intent(context, AnalogClockWidgetProvider::class.java).setAction(TICK).putExtra("due", next),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val alarms = context.getSystemService(AlarmManager::class.java)
        val manager = AppWidgetManager.getInstance(context)
        val renderClocks = WidgetTypography.needsClockUpdates(context) && WidgetTypography.liveIds(context, manager).isNotEmpty()
        val backupIntent = Intent(context, AnalogClockWidgetProvider::class.java).setAction(RECHECK)
        val backup = PendingIntent.getBroadcast(context, 1, backupIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        // Revocation cancels exact alarms and kills the app. A separate inexact alarm can
        // put the launcher's live TextClock back on screen even after that process death.
        if (renderClocks && backup == null) {
            val check = PendingIntent.getBroadcast(context, 1, backupIntent, PendingIntent.FLAG_IMMUTABLE)
            alarms.set(AlarmManager.RTC, next + MINUTE, check)
        } else if (!renderClocks && backup != null) {
            alarms.cancel(backup)
            backup.cancel()
        }
        if (!renderClocks && ids(context, manager).isEmpty()) {
            listenWhileRunning(context, false)
            alarms.cancel(tick)
            return
        }
        // RTC refreshes the whole clock without waking a sleeping device.
        if (alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExact(AlarmManager.RTC, next, tick)
                listenWhileRunning(context, false)
                return
            } catch (_: SecurityException) {
                // The user can revoke special access between the capability check and this call.
            }
        }
        listenWhileRunning(context, true)
        alarms.set(AlarmManager.RTC, next, tick)
    }

    fun recheck(context: Context) {
        PendingIntent.getBroadcast(context, 1, Intent(context, AnalogClockWidgetProvider::class.java).setAction(RECHECK),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.cancel()
        if (!WidgetTypography.needsClockUpdates(context)) refreshLive(context)
        schedule(context)
    }

    private fun refreshLive(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (id in WidgetTypography.liveIds(context, manager)) {
            val options = manager.getAppWidgetOptions(id)
            if (manager.getAppWidgetInfo(id)?.provider?.className == ClockWidgetProvider::class.java.name) {
                ClockWidgetProvider().render(context, manager, id, options)
            } else AnalogClockViews.render(context, manager, id, options)
        }
    }

    fun refresh(context: Context, due: Long) {
        val manager = AppWidgetManager.getInstance(context)
        val now = System.currentTimeMillis()
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalTime()
        val selected = ids(context, manager)
        if (selected.isNotEmpty()) {
            val frame = DiscFrame(context, local, if (now - due in 0L..3000L) local.minusMinutes(1) else null)
            for (id in selected) AnalogClockViews.render(context, manager, id, manager.getAppWidgetOptions(id), frame, AnalogFace.DISCS)
        }
        if (due == 0L || WidgetTypography.needsClockUpdates(context)) refreshLive(context)
        schedule(context)
    }
}

package com.marketwidget.rates

import android.annotation.TargetApi
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.SizeF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.remote.core.RemoteContext
import androidx.compose.remote.core.operations.RootContentBehavior
import androidx.compose.remote.creation.ExperimentalRemoteCreationApi
import androidx.compose.remote.creation.RemoteComposeWriterAndroid
import androidx.compose.remote.creation.Rc.FloatExpression.ADD
import androidx.compose.remote.creation.Rc.FloatExpression.DIV
import androidx.compose.remote.creation.Rc.FloatExpression.FLOOR
import androidx.compose.remote.creation.Rc.FloatExpression.MOD
import androidx.compose.remote.creation.Rc.FloatExpression.MUL
import androidx.compose.remote.creation.Rc.FloatExpression.SUB
import androidx.compose.remote.creation.platform.AndroidxRcPlatformServices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Isolated launcher experiment, not the production Pulse provider.
 * Capture once per update/resize; wall-clock expressions run in the remote player.
 */
class PulseRemoteComposeProbe : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        publish(context, manager, ids)

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?
    ) = publish(context, manager, intArrayOf(id))

    private fun publish(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // The Android 15 API is flagged; start with the platform-16 widget profile.
                if (Build.VERSION.SDK_INT >= 36) {
                    val bytes = withTimeout(7000L) { PulseRemoteDocument.capture(app) }
                    for (id in ids) {
                        val options = manager.getAppWidgetOptions(id)
                        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(120f, 120f)) { size ->
                            PulseRemoteDocument.views(app, bytes, PulseViews.side(size.width, size.height))
                        })
                    }
                } else manager.updateAppWidget(ids, status(app, R.string.pulse_rc_unsupported))
            } catch (e: Exception) {
                Log.w("PulseRC", "Capture or publication failed", e)
                manager.updateAppWidget(ids, status(app, R.string.pulse_rc_failed))
                if (e is CancellationException) throw e
            } catch (e: LinkageError) {
                Log.w("PulseRC", "Platform drawing API unavailable", e)
                manager.updateAppWidget(ids, status(app, R.string.pulse_rc_unsupported))
            } finally {
                pending?.finish()
            }
        }
    }

    private fun status(context: Context, text: Int) =
        RemoteViews(context.packageName, R.layout.widget_pulse_rc_status).apply {
            setTextViewText(R.id.pulse_rc_status, context.getString(text))
        }
}

/** App-owned digit rasterization avoids the launcher's font resource restrictions. */
internal object PulseRemoteDigits {
    /** Ten cells per strip, all on the same baseline. The player selects a cell by clipping. */
    fun strip(context: Context, part: PulseViews.Part, color: Int): Bitmap {
        val cell = part.width / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), part.weight, false)
            textSize = part.fontSize.toFloat()
            this.color = color
        }
        val bounds = Rect()
        paint.getTextBounds("0", 0, 1, bounds)
        val baseline = part.height / 2f - bounds.exactCenterY()
        return Bitmap.createBitmap(cell * 10, part.height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            for (digit in 0..9) {
                val text = digit.toString()
                paint.getTextBounds(text, 0, 1, bounds)
                canvas.drawText(text, (digit + .5f) * cell - bounds.exactCenterX(), baseline, paint)
            }
        }
    }
}

@TargetApi(36)
@OptIn(ExperimentalRemoteCreationApi::class)
@Suppress("RestrictedApiAndroidX")
internal object PulseRemoteDocument {
    // A native square constrains the player even when the launcher offers a tall 2×2 cell.
    fun views(context: Context, bytes: ByteArray, side: Float): RemoteViews {
        val player = RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(bytes)).build())
        return PulseViews.square(RemoteViews(context.packageName, R.layout.widget_pulse_rc), side).apply {
            removeAllViews(android.R.id.background)
            addView(android.R.id.background, player)
        }
    }

    suspend fun capture(context: Context): ByteArray {
        check(RemoteViews.DrawInstructions.getSupportedVersion() > 0) { "Draw instructions unavailable" }
        val units = PulseViews.UNITS
        val face = Bitmap.createBitmap(units, units, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(face)
        val background = requireNotNull(context.getDrawable(R.drawable.widget_background)).mutate()
        background.setBounds(0, 0, units, units)
        background.draw(canvas)
        val pill = requireNotNull(context.getDrawable(R.drawable.analog_date_pill)).mutate()
        val seconds = PulseViews.Part.SECOND
        pill.setBounds(seconds.x, seconds.y, seconds.x + seconds.width, seconds.y + seconds.height)
        pill.draw(canvas)
        // A flat protocol-6 document uses the framework's own fit-and-center transform.
        val doc = RemoteComposeWriterAndroid(units, units, "Pulse", 6, 0, AndroidxRcPlatformServices())
        doc.setRootContentBehavior(RootContentBehavior.NONE, RootContentBehavior.ALIGNMENT_CENTER,
            RootContentBehavior.SIZING_SCALE, RootContentBehavior.SCALE_FIT)
        doc.drawBitmap(face, 0f, 0f, units.toFloat(), units.toFloat(), null)
        val hour = RemoteContext.FLOAT_TIME_IN_HR
        val h = if (DateFormat.is24HourFormat(context)) hour
            else doc.floatExpression(hour, 11f, ADD, 12f, MOD, 1f, ADD)
        val m = doc.floatExpression(RemoteContext.FLOAT_TIME_IN_MIN, 60f, MOD)
        val s = doc.floatExpression(RemoteContext.FLOAT_TIME_IN_SEC, 60f, MOD)
        for ((part, value) in PulseViews.Part.entries.zip(listOf(h, m, s))) {
            val color = if (part == seconds) R.color.widget_button_text else R.color.widget_text_primary
            val strip = PulseRemoteDigits.strip(context, part, context.getColor(color))
            val cell = part.width / 2f
            val y = part.y.toFloat()
            for (index in 0..1) {
                val digit = if (index == 0) doc.floatExpression(value, 10f, DIV, FLOOR)
                    else doc.floatExpression(value, 10f, MOD)
                val x = part.x + index * cell
                val left = doc.floatExpression(x, digit, cell, MUL, SUB)
                val right = doc.floatExpression(left, strip.width.toFloat(), ADD)
                doc.save()
                doc.clipRect(x, y, x + cell, y + part.height)
                doc.drawBitmap(strip, left, y, right, y + part.height, null)
                doc.restore()
            }
        }
        val count = doc.bufferSize()
        require(count in 1..900_000) { "Unexpected document size: $count" }
        return doc.buffer().copyOf(count)
    }
}

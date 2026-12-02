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
import androidx.compose.remote.creation.ExperimentalRemoteCreationApi
import androidx.compose.remote.creation.compose.ExperimentalRemoteCreationComposeApi
import androidx.compose.remote.creation.compose.capture.captureSingleRemoteDocument
import androidx.compose.remote.creation.compose.capture.createCreationDisplayInfo
import androidx.compose.remote.creation.compose.layout.*
import androidx.compose.remote.creation.compose.modifier.*
import androidx.compose.remote.creation.compose.state.*
import androidx.compose.remote.creation.profile.RcPlatformProfiles
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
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
@OptIn(ExperimentalRemoteCreationComposeApi::class, ExperimentalRemoteCreationApi::class)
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
        val plate = face.asImageBitmap().rb
        val strips = PulseViews.Part.entries.associateWith { part ->
            val color = if (part == seconds) R.color.widget_button_text else R.color.widget_text_primary
            PulseRemoteDigits.strip(context, part, context.getColor(color)).asImageBitmap().rb
        }
        val is24 = DateFormat.is24HourFormat(context)
        val document = captureSingleRemoteDocument(
            context = context,
            creationDisplayInfo = createCreationDisplayInfo(context, Size(units.toFloat(), units.toFloat())),
            profile = RcPlatformProfiles.WIDGETS_V6
        ) {
            val hour = RemoteTimeVariables.hourOfDay
            val h = if (is24) hour else (hour + 11) % 12 + 1
            val m = RemoteTimeVariables.minuteOfDay % 60
            val s = RemoteTimeVariables.secondOfHour % 60
            RemoteCanvas(modifier = RemoteModifier.fillMaxSize()) {
                val factor = width.min(height) / units.toFloat().rf
                scale(factor, factor, RemoteOffset.Zero) {
                    drawImage(plate)
                    drawPair(PulseViews.Part.HOUR, strips.getValue(PulseViews.Part.HOUR), h)
                    drawPair(PulseViews.Part.MINUTE, strips.getValue(PulseViews.Part.MINUTE), m)
                    drawPair(seconds, strips.getValue(seconds), s)
                }
            }
        }
        require(document.bytes.size in 1..900_000) { "Unexpected document size" }
        return document.bytes
    }

    private fun RemoteDrawScope.drawPair(part: PulseViews.Part, strip: RemoteImageBitmap, value: RemoteInt) {
        val cell = part.width / 2
        for (index in 0..1) {
            val digit = if (index == 0) value / 10 else value % 10
            val x = part.x + index * cell
            val left = x.toFloat().rf
            val top = part.y.toFloat().rf
            clipRect(left, top, (x + cell).toFloat().rf, (part.y + part.height).toFloat().rf) {
                drawImage(strip, RemoteOffset(left - digit.toRemoteFloat() * cell.toFloat().rf, top))
            }
        }
    }
}

package com.marketwidget.rates

import android.annotation.TargetApi
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
                val views = if (Build.VERSION.SDK_INT >= 36) {
                    withTimeout(7000L) { PulseRemoteDocument.create(app) }
                } else status(app, R.string.pulse_rc_unsupported)
                manager.updateAppWidget(ids, views)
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
    const val WIDTH = 64
    const val HEIGHT = 112

    fun create(context: Context, weight: Int, color: Int): List<Bitmap> {
        require(weight == 500 || weight == 700)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), weight, false)
            textSize = 100f
            this.color = color
        }
        // One scale for all digits of a weight; center visible ink in equal cells.
        val bounds = (0..9).map { value -> Rect().also { paint.getTextBounds(value.toString(), 0, 1, it) } }
        val scale = minOf((WIDTH - 4f) / bounds.maxOf { it.width() }.coerceAtLeast(1),
            (HEIGHT - 4f) / bounds.maxOf { it.height() }.coerceAtLeast(1))
        paint.textSize *= scale
        return (0..9).map { value ->
            val text = value.toString()
            val ink = Rect().also { paint.getTextBounds(text, 0, 1, it) }
            Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap ->
                Canvas(bitmap).drawText(text, WIDTH / 2f - ink.exactCenterX(),
                    HEIGHT / 2f - ink.exactCenterY(), paint)
            }
        }
    }
}

@TargetApi(36)
@OptIn(ExperimentalRemoteCreationComposeApi::class, ExperimentalRemoteCreationApi::class)
@Suppress("RestrictedApiAndroidX")
internal object PulseRemoteDocument {
    suspend fun create(context: Context): RemoteViews {
        val reported = RemoteViews.DrawInstructions.getSupportedVersion()
        Log.i("PulseRC", "Host draw-instructions version: $reported")
        if (reported <= 0L) error("No draw-instructions support reported")
        val color = context.getColor(R.color.widget_text_primary)
        val bold = PulseRemoteDigits.create(context, 700, color).map { it.asImageBitmap().rb }
        val medium = PulseRemoteDigits.create(context, 500, color).map { it.asImageBitmap().rb }
        val background = drawableBitmap(context, R.drawable.widget_background, 240, 240).asImageBitmap().rb
        val pill = drawableBitmap(context, R.drawable.analog_date_pill, 96, 80).asImageBitmap().rb
        val is24 = DateFormat.is24HourFormat(context)
        val density = context.resources.displayMetrics.density
        val document = captureSingleRemoteDocument(
            context = context,
            creationDisplayInfo = createCreationDisplayInfo(context, Size(120f * density, 120f * density)),
            profile = RcPlatformProfiles.WIDGETS_V6
        ) {
            val hour = RemoteTimeVariables.hourOfDay
            val h = if (is24) hour else (hour + 11) % 12 + 1
            val minute = RemoteTimeVariables.minuteOfDay % 60
            val second = RemoteTimeVariables.secondOfHour % 60
            RemoteBox(modifier = RemoteModifier.fillMaxSize(), contentAlignment = RemoteAlignment.Center) {
                RemoteImage(background, null, RemoteModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                RemoteRow(horizontalArrangement = RemoteArrangement.spacedBy(3.rdp),
                    verticalAlignment = RemoteAlignment.CenterVertically) {
                    pair(h, bold, 29, 94)
                    RemoteColumn(verticalArrangement = RemoteArrangement.spacedBy(3.rdp),
                        horizontalAlignment = RemoteAlignment.CenterHorizontally) {
                        pair(minute, bold, 20, 45)
                        RemoteBox(modifier = RemoteModifier.width(42.rdp).height(36.rdp),
                            contentAlignment = RemoteAlignment.Center) {
                            RemoteImage(pill, null, RemoteModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            pair(second, medium, 13, 25)
                        }
                    }
                }
            }
        }
        // Keep the experiment's transaction small. A host may reject unsupported operations
        // asynchronously; successful publication does not prove that the launcher drew it.
        require(document.bytes.size in 1..900_000) { "Unexpected document size" }
        Log.i("PulseRC", "Published document bytes: ${document.bytes.size}")
        return RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(document.bytes)).build())
    }

    private fun drawableBitmap(context: Context, id: Int, width: Int, height: Int): Bitmap {
        val d = requireNotNull(context.getDrawable(id)).mutate()
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            d.setBounds(0, 0, width, height)
            d.draw(Canvas(it))
        }
    }

    @Composable
    @RemoteComposable
    private fun pair(value: RemoteInt, glyphs: List<RemoteImageBitmap>, width: Int, height: Int) {
        RemoteRow {
            digit(value / 10, glyphs, width, height)
            digit(value % 10, glyphs, width, height)
        }
    }

    @Composable
    @RemoteComposable
    private fun digit(value: RemoteInt, glyphs: List<RemoteImageBitmap>, width: Int, height: Int) {
        RemoteStateLayout(value, *(0..9).toList().toIntArray(),
            modifier = RemoteModifier.width(width.rdp).height(height.rdp)) { index ->
            RemoteImage(glyphs[index], index.toString().rs, RemoteModifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds)
        }
    }
}

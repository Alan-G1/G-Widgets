package com.marketwidget.rates

import android.content.Context
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

/** The Classic pair shares the already accepted Plus face-size policy.
 * Only square allocations need a centered inner background; other layouts
 * retain their existing geometry and IDs. */
internal object ClassicWidgetViews {
    fun face(size: SizeF): SizeF {
        val face = PulseViews.face(size.width, size.height)
        return SizeF(face.width, face.height)
    }

    private fun base(context: Context, face: SizeF, normal: Int, tall: Int,
                     square: Int, isTall: Boolean, id: Int? = null): RemoteViews {
        val isSquare = face.width == face.height
        return RemoteViews(context.packageName,
            GlassPresentation.layout(context, if (isSquare) square else if (isTall) tall else normal, id)).apply {
            if (isSquare) {
                val dp = TypedValue.COMPLEX_UNIT_DIP
                setViewLayoutWidth(android.R.id.background, face.width, dp)
                setViewLayoutHeight(android.R.id.background, face.height, dp)
            }
        }
    }

    fun clock(context: Context, face: SizeF, metrics: WidgetSizing.Clock, id: Int? = null): RemoteViews =
        base(context, face, R.layout.widget_clock, R.layout.widget_clock_tall,
            R.layout.widget_clock_square, metrics.tall, id).apply {
            val sp = TypedValue.COMPLEX_UNIT_SP
            if (metrics.tall) {
                setTextViewTextSize(R.id.clock_hour, sp, metrics.timeSp)
                setTextViewTextSize(R.id.clock_minute, sp, metrics.timeSp)
            } else setTextViewTextSize(R.id.clock_time, sp, metrics.timeSp)
            setTextViewTextSize(R.id.clock_date, sp, metrics.dateSp)
        }

    fun weather(context: Context, face: SizeF, metrics: WidgetSizing.Weather, id: Int? = null): RemoteViews =
        base(context, face, R.layout.widget_weather, R.layout.widget_weather_tall,
            R.layout.widget_weather_square, metrics.tall, id).apply {
            val sp = TypedValue.COMPLEX_UNIT_SP
            val dp = TypedValue.COMPLEX_UNIT_DIP
            setTextViewTextSize(R.id.weather_city, sp, metrics.citySp)
            setTextViewTextSize(R.id.weather_temp, sp, metrics.temperatureSp)
            setViewLayoutWidth(R.id.weather_icon, metrics.iconDp, dp)
            setViewLayoutHeight(R.id.weather_icon, metrics.iconDp, dp)
        }
    fun weatherPreview(context: Context, width: Float, height: Float): RemoteViews {
        val unit = WeatherSourceSettings.temperature(context)
        val face = face(SizeF(width, height))
        val metrics = WidgetSizing.weather(face.width, face.height, unit,
            context.resources.configuration.fontScale)
        val views = weather(context, face, metrics).apply {
            setTextViewText(R.id.weather_temp, unit.format("-16", null))
            setTextViewText(R.id.weather_city, context.getString(R.string.weather_preview_city))
            setImageViewResource(R.id.weather_icon, R.drawable.weather_snow)
            setContentDescription(R.id.weather_icon, context.getString(R.string.weather_condition_snow))
        }
        return WidgetTypography.apply(context, views, (face.width - 20f).coerceAtLeast(24f),
            preview = true, imageCount = 2)
    }
}

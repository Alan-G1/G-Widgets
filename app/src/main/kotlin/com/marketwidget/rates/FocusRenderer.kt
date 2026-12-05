package com.marketwidget.rates

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

internal enum class FocusMode(val layout: Int) {
    COMPACT(R.layout.widget_focus_compact), DUO(R.layout.widget_focus_duo), EXTENDED(R.layout.widget_focus_extended)
}

internal object FocusRenderer {
    // Use real host dimensions, not assumptions about a launcher's grid cells.
    fun mode(size: SizeF, fontScale: Float = 1f): FocusMode {
        val scale = fontScale.coerceAtLeast(1f)
        return when {
            size.width >= 220f && size.height >= 250f * scale -> FocusMode.EXTENDED
            size.width >= 220f && size.height >= 180f * scale -> FocusMode.DUO
            else -> FocusMode.COMPACT
        }
    }

    private data class Reading(val price: String, val change: Double?, val series: RateSeries, val stale: Boolean)
    private fun reading(context: Context, instrument: RateInstrument, period: RatePeriod, sample: Boolean): Reading {
        if (sample) {
            val value = when (instrument) {
                RateInstrument.BTC -> 92540.0
                RateInstrument.XRP -> .7481
                RateInstrument.TRX -> .2578
                else -> 145.0
            }
            val change = if (instrument == RateInstrument.TRX) -.36 else 4.28
            return Reading(WidgetRenderer.format(value.toString(), instrument.precision, ""), change,
                RateSeries(listOf(.94, .95, .945, .965, .955, .98, .97, .99, .98, 1.0).map { it * value }, null), false)
        }
        val cache = RatesStore.prefs(context)
        val raw = cache.getString(instrument.quoteKey, null)
        val at = cache.getLong(RatesStore.QUOTE_TIME_PREFIX + instrument.quoteKey, 0)
        val stale = raw != null && (at == 0L || System.currentTimeMillis() - at !in 0..45 * 60_000L ||
            cache.getBoolean(RatesStore.QUOTE_FAILED_PREFIX + instrument.quoteKey, false))
        val key = period.cacheKey(instrument)
        val change = if (stale) null else RateBadge.change(raw?.toDoubleOrNull(),
            RatesHistory.reference(context, key, 2 * 60 * 60_000L))
        return Reading(WidgetRenderer.format(raw, instrument.precision, "") + if (stale) " *" else "",
            change, RatesHistory.chart(context, key), stale)
    }

    private fun logo(instrument: RateInstrument): Int = when (instrument) {
        RateInstrument.BTC -> R.drawable.logo_btc
        RateInstrument.ETH -> R.drawable.logo_eth_bw_circle
        RateInstrument.GRAM -> R.drawable.logo_gram
        RateInstrument.MNT -> R.drawable.logo_mnt
        RateInstrument.BNB -> R.drawable.logo_bnb_circle
        RateInstrument.SOL -> R.drawable.logo_sol_circle
        RateInstrument.TRX -> R.drawable.logo_trx_circle
        RateInstrument.XRP -> R.drawable.logo_xrp_circle
        else -> R.drawable.logo_btc
    }

    private fun changeText(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        val format = DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.getDefault()))
        return (if (abs(value) < .005) "" else if (value > 0) "+" else "−") + format.format(abs(value)) + "%"
    }

    private fun fitText(context: Context, views: RemoteViews, id: Int, text: String, sp: Float,
                        widthDp: Float, weight: Int = 500) {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), weight, false)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
        }
        val fit = minOf(1f, (widthDp * metrics.density - 2f).coerceAtLeast(1f) / paint.measureText(text).coerceAtLeast(1f))
        views.setTextViewText(id, text)
        views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp * fit)
    }

    private val periods = intArrayOf(R.id.focus_period_day, R.id.focus_period_week, R.id.focus_period_month,
        R.id.focus_period_quarter, R.id.focus_period_year)
    private data class ExtraIds(val root: Int, val icon: Int, val label: Int, val price: Int, val change: Int, val chart: Int)
    private val extras = listOf(
        ExtraIds(R.id.focus_extra_1, R.id.focus_extra_1_icon, R.id.focus_extra_1_label,
            R.id.focus_extra_1_price, R.id.focus_extra_1_change, R.id.focus_extra_1_chart),
        ExtraIds(R.id.focus_extra_2, R.id.focus_extra_2_icon, R.id.focus_extra_2_label,
            R.id.focus_extra_2_price, R.id.focus_extra_2_change, R.id.focus_extra_2_chart)
    )

    fun build(context: Context, size: SizeF, requested: FocusConfig, id: Int? = null,
              variants: Int = 1, sample: Boolean = false): RemoteViews {
        val config = requested.normalized()
        val mode = mode(size, context.resources.configuration.fontScale)
        val compact = mode == FocusMode.COMPACT
        val extended = mode == FocusMode.EXTENDED
        val views = RemoteViews(context.packageName, mode.layout)
        if (id != null) WidgetAppearance.apply(context, views, android.R.id.background, id)
        val reading = reading(context, config.primary, config.period, sample)
        views.setImageViewResource(R.id.focus_icon, logo(config.primary))
        views.setTextViewText(R.id.focus_label, if (compact || size.width < 260f) config.primary.name else config.primary.pair)
        val padDp = if (compact || size.width in 250f..259.99f) 5f else 10f
        val padPx = (padDp * context.resources.displayMetrics.density + .5f).toInt()
        views.setViewPadding(android.R.id.background, padPx, padPx, padPx, padPx)
        val width = (size.width - 2 * padDp).coerceAtLeast(1f)
        if (compact) views.setViewLayoutWidth(R.id.focus_badge, 54f, TypedValue.COMPLEX_UNIT_DIP)
        fitText(context, views, R.id.focus_price, reading.price, if (compact) 23f else 30f,
            if (compact) width else width - 48f, 700)
        views.setContentDescription(R.id.focus_price, if (reading.stale)
            context.getString(R.string.widget_stale_reading, reading.price) else reading.price)
        val badge = RateBadge.render(context, reading.change)
        views.setImageViewBitmap(R.id.focus_badge, badge.bitmap)
        views.setContentDescription(R.id.focus_badge, context.getString(R.string.rates_change_description,
            context.getString(config.period.label), badge.text))
        val budget = WidgetRaster.perImage(context, variants, 8)
        val extrasHeight = if (compact || config.secondary.isEmpty()) 0f else if (extended) config.secondary.size * 48f + 4f else 52f
        val chartHeight = (size.height - (if (compact) 106f else 116f) - extrasHeight).coerceAtLeast(8f)
        views.setImageViewBitmap(R.id.focus_chart, sparkline(context, reading.series.values, reading.series.timestamps,
            widthDp = (width - if (extended) 56f else 0f).coerceAtLeast(8f),
            heightDp = chartHeight, budget = budget, grid = extended, strokeDp = 2f))
        views.setContentDescription(R.id.focus_chart, context.getString(R.string.rates_chart_description,
            config.primary.pair, context.getString(config.period.label)))
        if (extended) {
            val lo = reading.series.values.minOrNull()
            val hi = reading.series.values.maxOrNull()
            fun axis(value: Double?) = WidgetRenderer.format(value?.toString(), config.primary.precision.coerceAtMost(4), "")
            views.setTextViewText(R.id.focus_axis_high, axis(hi))
            views.setTextViewText(R.id.focus_axis_mid, axis(if (lo != null && hi != null) (lo + hi) / 2 else null))
            views.setTextViewText(R.id.focus_axis_low, axis(lo))
        }
        val cycle = compact || width < 240f
        if (!compact) {
            views.setViewVisibility(R.id.focus_periods, if (cycle) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.focus_period_next, if (cycle) View.VISIBLE else View.GONE)
        }
        if (cycle) {
            views.setTextViewText(R.id.focus_period_next, context.getString(config.period.label) + "  ›")
            views.setContentDescription(R.id.focus_period_next, context.getString(R.string.focus_next_period,
                context.getString(config.period.label)))
            if (id != null) views.setOnClickPendingIntent(R.id.focus_period_next,
                FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_NEXT))
        } else {
            for ((index, period) in RatePeriod.entries.withIndex()) {
                val viewId = periods[index]
                views.setInt(viewId, "setBackgroundResource",
                    if (period == config.period) R.drawable.focus_period_active else R.drawable.focus_period_idle)
                if (id != null) views.setOnClickPendingIntent(viewId,
                    FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_PERIOD, period.name))
            }
        }
        if (!compact) {
            views.setViewVisibility(R.id.focus_extras, if (config.secondary.isEmpty()) View.GONE else View.VISIBLE)
            for ((index, slot) in extras.withIndex()) {
                val instrument = config.secondary.getOrNull(index)
                views.setViewVisibility(slot.root, if (instrument == null) View.GONE else View.VISIBLE)
                if (instrument == null) continue
                val item = reading(context, instrument, config.period, sample)
                views.setImageViewResource(slot.icon, logo(instrument))
                views.setTextViewText(slot.label, instrument.name)
                fitText(context, views, slot.price, item.price, 14f,
                    if (extended) width * .42f else width / config.secondary.size - 12f)
                views.setTextViewText(slot.change, changeText(item.change))
                views.setTextColor(slot.change, context.getColor(when {
                    item.change == null || abs(item.change) < .005 -> R.color.widget_text_secondary
                    item.change > 0 -> R.color.rates_badge_up
                    else -> R.color.rates_badge_down
                }))
                if (extended) views.setImageViewBitmap(slot.chart,
                    sparkline(context, item.series.values, item.series.timestamps, budget = budget))
                views.setContentDescription(slot.root, context.getString(R.string.focus_promote, instrument.pair,
                    item.price, changeText(item.change)))
                if (id != null) views.setOnClickPendingIntent(slot.root,
                    FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_PROMOTE, instrument.name))
            }
            if (id != null) views.setOnClickPendingIntent(R.id.focus_refresh,
                FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_REFRESH))
        }
        if (id != null) views.setOnClickPendingIntent(R.id.focus_header, FocusWidgets.settings(context, id))
        if (sample) views.setContentDescription(android.R.id.background, context.getString(R.string.rates_sample_data))
        return WidgetTypography.apply(context, views, width, variants = variants, imageCount = 18)
    }
}

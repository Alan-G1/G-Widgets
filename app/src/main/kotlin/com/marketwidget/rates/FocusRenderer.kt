package com.marketwidget.rates

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews

internal enum class FocusMode(val layout: Int) {
    COMPACT(R.layout.widget_focus_compact), DUO(R.layout.widget_focus_duo), EXTENDED(R.layout.widget_focus_extended)
}

internal object FocusRenderer {
    // Use real host dimensions, not assumptions about a launcher's grid cells.
    fun mode(size: SizeF, fontScale: Float = 1f): FocusMode {
        val scale = fontScale.coerceAtLeast(1f)
        return when {
            size.width >= 260f && size.height >= 240f * scale -> FocusMode.EXTENDED
            size.width >= 130f && size.height >= 166f * scale -> FocusMode.DUO
            else -> FocusMode.COMPACT
        }
    }

    private data class Reading(val price: String, val change: Double?, val series: RateSeries, val stale: Boolean)
    private fun reading(context: Context, instrument: RateInstrument, period: RatePeriod, sample: Boolean): Reading {
        val suffix = if (instrument.cbrId != null) " ₽" else ""
        if (sample) {
            val value = when (instrument) {
                RateInstrument.USD -> 95.0
                RateInstrument.EUR -> 103.0
                RateInstrument.CNY -> 13.2
                RateInstrument.BTC -> 92540.0
                RateInstrument.XRP -> .7481
                RateInstrument.DOGE -> .1428
                RateInstrument.XAUT -> 3750.25
                RateInstrument.TRX -> .2578
                else -> 145.0
            }
            val change = if (instrument == RateInstrument.TRX) -.36 else 4.28
            return Reading(WidgetRenderer.format(value.toString(), instrument.precision, suffix), change,
                RateSeries(listOf(.94, .95, .945, .965, .955, .98, .97, .99, .98, 1.0).map { it * value }, null), false)
        }
        val cache = RatesStore.prefs(context)
        val source = FocusWidgets.fiatSource
        val quoteKey = source.quoteKey(instrument)
        val raw = cache.getString(quoteKey, null)
        val at = cache.getLong(RatesStore.QUOTE_TIME_PREFIX + quoteKey, 0)
        val stale = raw != null && (at == 0L || System.currentTimeMillis() - at !in 0..45 * 60_000L ||
            cache.getBoolean(RatesStore.QUOTE_FAILED_PREFIX + quoteKey, false))
        val key = period.cacheKey(instrument, source)
        val change = if (stale) null else RateBadge.change(raw?.toDoubleOrNull(),
            RatesHistory.reference(context, key, source.referenceMaxAgeMs(instrument)))
        return Reading(WidgetRenderer.format(raw, instrument.precision, suffix) + if (stale) " *" else "",
            change, RatesHistory.chart(context, key), stale)
    }

    fun logo(instrument: RateInstrument): Int = when (instrument) {
        RateInstrument.USD -> R.drawable.flag_us
        RateInstrument.EUR -> R.drawable.flag_eu
        RateInstrument.CNY -> R.drawable.flag_cn
        RateInstrument.BTC -> R.drawable.logo_btc
        RateInstrument.ETH -> R.drawable.logo_eth_bw_circle
        RateInstrument.GRAM -> R.drawable.logo_gram
        RateInstrument.MNT -> R.drawable.logo_mnt
        RateInstrument.BNB -> R.drawable.logo_bnb_circle
        RateInstrument.SOL -> R.drawable.logo_sol_circle
        RateInstrument.TRX -> R.drawable.logo_trx_circle
        RateInstrument.XRP -> R.drawable.logo_xrp_circle
        RateInstrument.DOGE -> R.drawable.logo_doge_circle
        RateInstrument.XAUT -> R.drawable.logo_xaut_circle
    }

    private fun setLogo(views: RemoteViews, id: Int, instrument: RateInstrument) {
        val chineseFlag = instrument == RateInstrument.CNY
        views.setImageViewResource(id, logo(instrument))
        views.setInt(id, "setBackgroundResource", if (chineseFlag) R.drawable.bg_flag_cn_circle else 0)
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
    private data class ExtraIds(val root: Int, val icon: Int, val label: Int, val price: Int, val change: Int)
    private val extras = listOf(
        ExtraIds(R.id.focus_extra_1, R.id.focus_extra_1_icon, R.id.focus_extra_1_label,
            R.id.focus_extra_1_price, R.id.focus_extra_1_change),
        ExtraIds(R.id.focus_extra_2, R.id.focus_extra_2_icon, R.id.focus_extra_2_label,
            R.id.focus_extra_2_price, R.id.focus_extra_2_change)
    )

    fun build(context: Context, size: SizeF, requested: FocusConfig, id: Int? = null,
              variants: Int = 1, sample: Boolean = false): RemoteViews {
        val config = requested.normalized()
        val mode = mode(size, context.resources.configuration.fontScale)
        val compact = mode == FocusMode.COMPACT
        val extended = mode == FocusMode.EXTENDED
        val views = RemoteViews(context.packageName, GlassPresentation.layout(context, mode.layout, id))
        if (id != null) WidgetAppearance.apply(context, views, android.R.id.background, id)
        val glass = GlassPresentation.hasFrame(context, views, id)
        if (glass && !compact) {
            views.setInt(R.id.focus_extra_1, "setBackgroundResource", R.drawable.glass_focus_extra_card)
            views.setInt(R.id.focus_extra_2, "setBackgroundResource", R.drawable.glass_focus_extra_card)
        } else if (!compact) {
            views.setInt(R.id.focus_extra_1, "setBackgroundResource", R.drawable.focus_extra_card)
            views.setInt(R.id.focus_extra_2, "setBackgroundResource", R.drawable.focus_extra_card)
        }
        val reading = reading(context, config.primary, config.period, sample)
        val scale = context.resources.configuration.fontScale.coerceAtLeast(1f)
        val density = context.resources.displayMetrics.density
        val padDp = when (mode) {
            FocusMode.COMPACT -> maxOf(10f, size.width * .075f)
            FocusMode.DUO -> context.resources.getDimensionPixelSize(R.dimen.focus_duo_padding) / density
            FocusMode.EXTENDED -> 10f
        }
        val verticalPadDp = when {
            compact -> minOf(8f, maxOf(3f, size.height * .05f))
            else -> padDp
        }
        val padPx = (padDp * density + .5f).toInt()
        val verticalPadPx = (verticalPadDp * density + .5f).toInt()
        views.setViewPadding(GlassPresentation.paddingTarget(views), padPx, verticalPadPx, padPx, verticalPadPx)
        val width = (size.width - 2 * padDp).coerceAtLeast(1f)
        val singleDuo = mode == FocusMode.DUO && config.secondary.isEmpty()
        val periodRow = extended || (singleDuo && width >= 150f * scale)
        val refresh = !compact && (extended || size.width >= 280f)
        val headerWidth = width - if (refresh) 48f else 0f
        val topRowInsetDp = if (mode == FocusMode.DUO)
            context.resources.getDimensionPixelSize(R.dimen.focus_duo_top_row_inset) / density else 0f
        val topRowWidth = headerWidth - 2 * topRowInsetDp
        val iconWidth = if (compact) 16f else 22f
        val badgeWidth = if (topRowWidth < 150f) 50f else 66f
        val compactRowHeight = 16f * scale
        setLogo(views, R.id.focus_icon, config.primary)
        val label = if (compact || topRowWidth < 178f) config.primary.name else config.primary.pair
        fitText(context, views, R.id.focus_label, label, if (compact) 12f else 13f,
            topRowWidth - iconWidth - (if (compact) 0f else badgeWidth) - 4f)
        val priceSp = if (compact) minOf(34f, (size.height - 2 * verticalPadDp -
            2 * compactRowHeight - 4f).coerceAtLeast(10f) * .85f / scale) else 30f
        val priceWidth = headerWidth - when {
            compact -> 0f
            extended || singleDuo -> 0f
            else -> 48f
        }
        fitText(context, views, R.id.focus_price, reading.price, priceSp, priceWidth, 700)
        views.setContentDescription(R.id.focus_price, if (reading.stale)
            context.getString(R.string.widget_stale_reading, reading.price) else reading.price)
        val badge = if (compact) RateBadge.render(context, reading.change,
            maxWidthDp = minOf(62f, width * .66f), snug = true)
        else RateBadge.render(context, reading.change)
        val actualBadgeWidth = if (compact) badge.bitmap.width / density else badgeWidth
        views.setViewLayoutWidth(R.id.focus_badge, actualBadgeWidth, TypedValue.COMPLEX_UNIT_DIP)
        if (compact) {
            views.setViewLayoutHeight(R.id.focus_compact_title, compactRowHeight, TypedValue.COMPLEX_UNIT_DIP)
            views.setViewLayoutHeight(R.id.focus_compact_footer, compactRowHeight, TypedValue.COMPLEX_UNIT_DIP)
        }
        views.setImageViewBitmap(R.id.focus_badge, badge.bitmap)
        views.setContentDescription(R.id.focus_badge, context.getString(R.string.rates_change_description,
            context.getString(config.period.label), badge.text))
        if (compact) {
            fitText(context, views, R.id.focus_period_label, context.getString(config.period.label),
                11f, width - actualBadgeWidth - 5f)
        } else {
            val cardHeight = (if (extended) 52f else 64f) * scale
            val extrasHeight = if (config.secondary.isEmpty()) 0f else cardHeight + 6f
            val headerHeight = if (extended) maxOf(48f, 60f * scale) else 22f + maxOf(48f, 38f * scale)
            val chartHeight = (size.height - 2 * verticalPadDp - headerHeight -
                (if (singleDuo) 52f else if (extended) 48f else 0f) - extrasHeight).coerceAtLeast(8f)
            val budget = WidgetRaster.perImage(context, variants, 8)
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
            if (mode == FocusMode.DUO) {
                views.setViewVisibility(R.id.focus_period_next, if (singleDuo) View.GONE else View.VISIBLE)
                views.setViewVisibility(R.id.focus_periods, if (periodRow) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.focus_period_footer_next, if (singleDuo && !periodRow) View.VISIBLE else View.GONE)
                views.setViewLayoutMargin(R.id.focus_periods, RemoteViews.MARGIN_TOP, 4f, TypedValue.COMPLEX_UNIT_DIP)
            }
            if (periodRow) {
                for ((index, period) in RatePeriod.entries.withIndex()) {
                    val viewId = periods[index]
                    views.setInt(viewId, "setBackgroundResource",
                        if (period == config.period) R.drawable.focus_period_active else if (glass) R.drawable.glass_focus_period_idle else R.drawable.focus_period_idle)
                    views.setColor(viewId, "setTextColor", if (period == config.period) R.color.widget_button_text else R.color.widget_text_primary)
                    if (id != null) views.setOnClickPendingIntent(viewId,
                        FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_PERIOD, period.name))
                }
            } else {
                val nextButton = if (singleDuo) R.id.focus_period_footer_next else R.id.focus_period_next
                views.setColor(nextButton, "setTextColor", R.color.widget_button_text)
                views.setInt(nextButton, "setBackgroundResource", R.drawable.focus_period_active)
                views.setTextViewText(nextButton, context.getString(config.period.label) + " ›")
                views.setContentDescription(nextButton, context.getString(R.string.focus_next_period,
                    context.getString(config.period.label)))
                if (id != null) views.setOnClickPendingIntent(nextButton,
                    FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_NEXT))
            }
            views.setViewVisibility(R.id.focus_extras, if (config.secondary.isEmpty()) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.focus_extra_gap, if (config.secondary.size == 2) View.VISIBLE else View.GONE)
            val cardWidth = (width - if (config.secondary.size == 2) 6f else 0f) /
                config.secondary.size.coerceAtLeast(1)
            for ((index, slot) in extras.withIndex()) {
                val instrument = config.secondary.getOrNull(index)
                views.setViewVisibility(slot.root, if (instrument == null) View.GONE else View.VISIBLE)
                if (instrument == null) continue
                views.setViewLayoutHeight(slot.root, cardHeight, TypedValue.COMPLEX_UNIT_DIP)
                val item = reading(context, instrument, config.period, sample)
                setLogo(views, slot.icon, instrument)
                val extraBadgeWidth = minOf(if (extended) 60f else 66f, (if (extended) cardWidth * .46f else cardWidth - 12f).coerceAtLeast(1f))
                fitText(context, views, slot.label, instrument.name, 11f, cardWidth - 30f - if (extended) extraBadgeWidth else 0f)
                fitText(context, views, slot.price, item.price, 15f, cardWidth - 12f)
                val extraBadge = RateBadge.render(context, item.change)
                views.setViewLayoutWidth(slot.change, extraBadgeWidth, TypedValue.COMPLEX_UNIT_DIP)
                views.setImageViewBitmap(slot.change, extraBadge.bitmap)
                views.setContentDescription(slot.change, context.getString(R.string.rates_change_description,
                    context.getString(config.period.label), extraBadge.text))
                views.setContentDescription(slot.root, context.getString(R.string.focus_promote, instrument.pair,
                    item.price, extraBadge.text))
                if (id != null) views.setOnClickPendingIntent(slot.root,
                    FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_PROMOTE, instrument.name))
            }
            views.setViewVisibility(R.id.focus_refresh, if (refresh) View.VISIBLE else View.GONE)
            if (refresh && id != null) views.setOnClickPendingIntent(R.id.focus_refresh,
                FocusWidgets.action(context, id, FocusWidgetProvider.ACTION_REFRESH))
        }
        if (id != null) views.setOnClickPendingIntent(R.id.focus_header, FocusWidgets.settings(context, id))
        if (sample) views.setContentDescription(android.R.id.background, context.getString(R.string.rates_sample_data))
        return WidgetTypography.apply(context, views, width, variants = variants, imageCount = 18).also {
            GlassPresentation.finish(context, it, id, size.width, size.height, variants)
        }
    }
}

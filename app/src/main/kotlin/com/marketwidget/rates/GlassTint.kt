package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.roundToInt

/** A single user-selected opacity for every Glass instance, independent of wallpaper brightness. */
internal object GlassTint {
    const val MAX_PERCENT = 60
    const val STEP = 5
    fun normalize(percent: Int): Int = ((percent.coerceIn(0, MAX_PERCENT) + STEP / 2) / STEP) * STEP

    private data class Key(val radius: Float, val tone: GlassPalette.Tone, val percent: Int)
    private val cache = java.util.WeakHashMap<Bitmap, Pair<Key, Bitmap>>()

    internal fun color(tone: GlassPalette.Tone, percent: Int): Int =
        (normalize(percent) * 255f / 100f).roundToInt().shl(24) or
            (if (tone == GlassPalette.Tone.LIGHT) Color.BLACK else Color.WHITE).and(0xffffff)

    @Synchronized fun apply(base: Bitmap, radius: Float, tone: GlassPalette.Tone, percent: Int): Bitmap {
        val amount = normalize(percent)
        if (amount == 0) return base
        // ClockGlassImage draws a <= 1.35px stroke at the silhouette. Leave
        // its entire antialiased footprint and transparent outer pixels alone.
        val inset = 2.5f
        if (minOf(base.width, base.height) <= inset * 2) return base
        val r = radius.coerceIn(0f, minOf(base.width, base.height) / 2f)
        val key = Key(r, tone, amount)
        cache[base]?.let { if (it.first == key && !it.second.isRecycled) return it.second }
        val result = base.copy(Bitmap.Config.ARGB_8888, true)
        val inner = RectF(inset, inset, base.width - inset, base.height - inset)
        val innerRadius = (r - inset).coerceAtLeast(0f)
        Canvas(result).drawRoundRect(inner, innerRadius, innerRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GlassTint.color(tone, amount) })
        cache[base] = key to result
        return result
    }
}

package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.roundToInt

/** A single user-selected opacity for every Glass instance, independent of wallpaper brightness. */
internal object GlassTint {
    const val MAX_PERCENT = 60
    const val STEP = 5
    fun normalize(percent: Int): Int = ((percent.coerceIn(0, MAX_PERCENT) + STEP / 2) / STEP) * STEP

    private data class Key(val rim: ClockGlassImage.Rim, val tone: GlassPalette.Tone, val percent: Int)
    private val cache = java.util.WeakHashMap<Bitmap, Pair<Key, Bitmap>>()

    internal fun color(tone: GlassPalette.Tone, percent: Int): Int =
        (normalize(percent) * 255f / 100f).roundToInt().shl(24) or
            (if (tone == GlassPalette.Tone.LIGHT) Color.BLACK else Color.WHITE).and(0xffffff)

    @Synchronized fun apply(base: Bitmap, rim: ClockGlassImage.Rim, tone: GlassPalette.Tone, percent: Int): Bitmap {
        val amount = normalize(percent)
        val key = Key(rim, if (amount == 0) GlassPalette.Tone.LIGHT else tone, amount)
        cache[base]?.let { if (it.first == key && !it.second.isRecycled) return it.second }
        val result = base.copy(Bitmap.Config.ARGB_8888, true)
        if (amount != 0) {
            // SRC_ATOP covers the entire existing surface, preserving the
            // silhouette's alpha, including partially covered corner pixels.
            // No inset, no un-tinted band and no tint outside the silhouette.
            Canvas(result).drawPaint(Paint().apply {
                color = GlassTint.color(tone, amount)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
            })
        }
        ClockGlassImage.drawRim(result, rim)
        cache[base] = key to result
        return result
    }
}

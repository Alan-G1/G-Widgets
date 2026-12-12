package com.marketwidget.rates

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import com.google.android.material.materialswitch.MaterialSwitch

/** A smaller visual switch, with the original 48dp+ hit target and accessibility semantics. */
class CompactRatesSwitch @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : MaterialSwitch(context, attrs) {
    override fun onDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.scale(.85f, .85f, width / 2f, height / 2f)
        super.onDraw(canvas)
        canvas.restoreToCount(save)
    }
}

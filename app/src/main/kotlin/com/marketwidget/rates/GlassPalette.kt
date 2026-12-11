package com.marketwidget.rates

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.AnalogClock
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView

/** Explicit global Glass ink; never sample wallpaper luminance. Preserve transparent glyph
 *  placeholders, colored logos, percent badges and the glass bitmaps themselves. */
internal object GlassPalette {
    enum class Tone { LIGHT, DARK }
    fun primary(context: Context, tone: Tone) = context.getColor(
        if (tone == Tone.LIGHT) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900)
    fun secondary(context: Context, tone: Tone) = context.getColor(
        if (tone == Tone.LIGHT) android.R.color.system_neutral2_200 else android.R.color.system_neutral2_800)
    fun accent(context: Context, tone: Tone) = context.getColor(
        if (tone == Tone.LIGHT) android.R.color.system_accent1_100 else android.R.color.system_accent1_900)
    private fun name(context: Context, id: Int) = if (id == View.NO_ID) "" else
        runCatching { context.resources.getResourceEntryName(id) }.getOrDefault("")
    private fun mapped(context: Context, original: Int, tone: Tone, name: String): Int {
        val color = when {
            name.startsWith("search_") && name != "search_field" -> accent(context,tone)
            name.contains("chart") || name.startsWith("analog_number") ||
                name.startsWith("disc_") && name != "disc_window" ||
                name == "analog_marks" || name == "weather_pulse_icon" || name == "weather_icon" -> accent(context,tone)
            original == context.getColor(R.color.widget_text_secondary) -> secondary(context,tone)
            else -> primary(context,tone)
        }
        return (color and 0xffffff) or (Color.alpha(original) shl 24)
    }
    private fun visit(view: View, action: (View) -> Unit) {
        // ViewFlipper keeps its inactive child GONE. Both digit masks must
        // receive the same palette before either can become visible.
        if (view.visibility == View.GONE && view.parent !is android.widget.ViewFlipper) return
        action(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i),action)
    }
    fun apply(context: Context, views: RemoteViews, root: View, tone: Tone) {
        visit(root) { v ->
            if (v.id == View.NO_ID) return@visit
            val n = name(context,v.id)
            when (v) {
                is TextView -> {
                    if (Color.alpha(v.currentTextColor) > 0) views.setTextColor(v.id,mapped(context,v.currentTextColor,tone,n))
                    if (n.startsWith("divider_")) views.setColorStateList(v.id,"setBackgroundTintList",
                        ColorStateList.valueOf((primary(context,tone) and 0xffffff) or 0x66000000))
                }
                is ImageView -> {
                    val tint = v.imageTintList?.defaultColor
                    if (n == "analog_marks") views.setColorStateList(v.id,"setImageTintList",ColorStateList.valueOf(accent(context,tone)))
                    else if (tint != null && Color.alpha(tint)>0 && n != "glass_texture" && n != "glass_disc_window")
                        views.setColorStateList(v.id,"setImageTintList",ColorStateList.valueOf(mapped(context,tint,tone,n)))
                }
                is AnalogClock -> {
                    for (method in listOf("setHourHandTintList","setMinuteHandTintList"))
                        views.setColorStateList(v.id,method,ColorStateList.valueOf(primary(context,tone)))
                    for (method in listOf("setSecondHandTintList","setDialTintList"))
                        views.setColorStateList(v.id,method,ColorStateList.valueOf(accent(context,tone)))
                }
            }
        }
    }
    fun apply(context: Context, views: RemoteViews, tone: Tone) =
        apply(context,views,views.apply(context,FrameLayout(context)),tone)

    /** The settings preview is a real View tree. Return an undo action for Material. */
    fun preview(context: Context, root: View, tone: Tone): () -> Unit {
        val undo = mutableListOf<() -> Unit>()
        visit(root) { v ->
            val n = name(context,v.id)
            when (v) {
                is TextView -> {
                    val original = v.textColors
                    if (Color.alpha(original.defaultColor)>0) {
                        v.setTextColor(mapped(context,original.defaultColor,tone,n))
                        undo.add { v.setTextColor(original) }
                    }
                    if (n.startsWith("divider_")) {
                        val originalTint = v.backgroundTintList
                        v.backgroundTintList = ColorStateList.valueOf((primary(context,tone) and 0xffffff) or 0x66000000)
                        undo.add { v.backgroundTintList = originalTint }
                    }
                }
                is ImageView -> {
                    val original = v.imageTintList
                    if (n == "analog_marks" || original != null && Color.alpha(original.defaultColor)>0) {
                        v.imageTintList = ColorStateList.valueOf(if (n == "analog_marks") accent(context,tone)
                            else mapped(context,original!!.defaultColor,tone,n))
                        undo.add { v.imageTintList = original }
                    }
                }
                is AnalogClock -> {
                    val hour = v.hourHandTintList; val minute = v.minuteHandTintList
                    val second = v.secondHandTintList; val dial = v.dialTintList
                    v.hourHandTintList = ColorStateList.valueOf(primary(context,tone))
                    v.minuteHandTintList = ColorStateList.valueOf(primary(context,tone))
                    v.secondHandTintList = ColorStateList.valueOf(accent(context,tone))
                    v.dialTintList = ColorStateList.valueOf(accent(context,tone))
                    undo.add { v.hourHandTintList = hour; v.minuteHandTintList = minute
                        v.secondHandTintList = second; v.dialTintList = dial }
                }
            }
        }
        return { undo.asReversed().forEach { it() } }
    }
}

package com.marketwidget.rates

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class PulseDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private fun px(dp: Int) = (dp * app.resources.displayMetrics.density).roundToInt()

    @Test fun sixDigitsInTallHost() {
        val activity = instrumentation.startActivitySync(Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as MainActivity
        val directory = File(app.externalCacheDir, "pulse-check").apply { mkdirs() }
        try {
            for (name in listOf("preview", "pulse", "rootplayer", "remote")) {
                val views = when (name) {
                    "preview" -> PulseViews.preview(app)
                    "pulse" -> PulseViews.live(app, 120f, 172f)
                    else -> runBlocking {
                        val bytes = withContext(Dispatchers.Main) { withTimeout(10000) { PulseRemoteDocument.capture(app) } }
                        if (name == "rootplayer")
                            RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(bytes)).build())
                        else PulseRemoteDocument.views(app, bytes, 120f)
                    }
                }
                lateinit var root: View
                instrumentation.runOnMainSync {
                    val host = FrameLayout(activity).apply { setBackgroundColor(Color.MAGENTA) }
                    activity.setContentView(host)
                    // Parcel as it would be crossing into another process.
                    val parcel = android.os.Parcel.obtain()
                    val copy = try {
                        views.writeToParcel(parcel, 0)
                        parcel.setDataPosition(0)
                        RemoteViews.CREATOR.createFromParcel(parcel)
                    } finally { parcel.recycle() }
                    root = copy.apply(activity, host)
                    host.addView(root, FrameLayout.LayoutParams(px(120), px(172), Gravity.CENTER))
                    if (name == "pulse") {
                        for ((part, literal) in PulseViews.Part.entries.zip(listOf("11", "40", "16"))) {
                            root.findViewById<TextClock>(part.id).apply {
                                format12Hour = "'$literal'"
                                format24Hour = "'$literal'"
                            }
                        }
                    }
                }
                Thread.sleep(1000)
                val screen = IntArray(2)
                instrumentation.runOnMainSync { root.getLocationInWindow(screen) }
                val region = Rect(screen[0], screen[1], screen[0] + root.width, screen[1] + root.height)
                fun shot(label: String): Bitmap {
                    val bmp = Bitmap.createBitmap(region.width(), region.height(), Bitmap.Config.ARGB_8888)
                    val done = CountDownLatch(1)
                    var result = -1
                    PixelCopy.request(activity.window, region, bmp, { result = it; done.countDown() }, Handler(Looper.getMainLooper()))
                    assertTrue(done.await(5, TimeUnit.SECONDS))
                    assertEquals(PixelCopy.SUCCESS, result)
                    File(directory, "$label.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    return bmp
                }
                fun dump(v: View) {
                    android.util.Log.i("PulseDeviceTest", "$name ${v.javaClass.name} ${v.width}x${v.height} at ${v.x},${v.y}")
                    if (v is android.view.ViewGroup) for (i in 0 until v.childCount) dump(v.getChildAt(i))
                }
                instrumentation.runOnMainSync { dump(root) }
                val first = shot(name)
                val colors = mutableMapOf<Int, Int>()
                for (y in 0 until first.height) for (x in 0 until first.width) {
                    val pixel = first.getPixel(x,y)
                    colors[pixel] = (colors[pixel] ?: 0) + 1
                }
                android.util.Log.i("PulseDeviceTest", "$name colors: ${colors.entries.sortedByDescending { it.value }.take(8)}")
                if (name == "rootplayer") continue
                val size = first.width
                val top = (first.height - size) / 2
                assertEquals("$name filled the tall host", Color.MAGENTA, first.getPixel(size / 2, 1))
                assertEquals("$name bottom margin", Color.MAGENTA, first.getPixel(size / 2, first.height - 2))
                assertNotEquals("$name missing face", Color.MAGENTA, first.getPixel(size / 2, top + px(4)))
                for (part in PulseViews.Part.entries) {
                    val target = app.getColor(if (part == PulseViews.Part.SECOND) R.color.widget_button_text else R.color.widget_text_primary)
                    for (n in 0..1) {
                        val cell = part.width / 2
                        var count = 0
                        val left = (part.x + cell * n) * size / PulseViews.UNITS
                        val right = (part.x + cell * (n + 1)) * size / PulseViews.UNITS
                        for (x in left until right) for (y in (top + part.y * size / PulseViews.UNITS) until
                            (top + (part.y + part.height) * size / PulseViews.UNITS)) {
                            val v = first.getPixel(x,y)
                            if (abs(Color.red(v) - Color.red(target)) < 8 && abs(Color.blue(v) - Color.blue(target)) < 8 &&
                                abs(Color.green(v) - Color.green(target)) < 8) count++
                        }
                        assertTrue("$name ${part.name} digit $n empty ($count px)", count > 10)
                    }
                }
                if (name == "remote") {
                    Thread.sleep(1300)
                    val later = shot("remote-next")
                    val part = PulseViews.Part.SECOND
                    val left = part.x * size / PulseViews.UNITS
                    val y = top + part.y * size / PulseViews.UNITS
                    fun seconds(b: Bitmap) = Bitmap.createBitmap(b, left, y, part.width * size / PulseViews.UNITS, part.height * size / PulseViews.UNITS)
                    assertFalse("RC seconds did not advance", seconds(first).sameAs(seconds(later)))
                }
            }
        } finally { instrumentation.runOnMainSync { activity.finish() } }
    }
}

package com.marketwidget.rates

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

internal object ClockGlass {
    private const val LABEL = "G•Widgets glass · "
    data class Position(val launcher: String, val bounds: Rect, val shape: GlassPresentation.Shape)
    data class Frame(val position: Position, val bitmap: Bitmap, val steps: Int)

    val frames = java.util.concurrent.ConcurrentHashMap<Int, Frame>()
    @Volatile var active = false
    @Volatile var clearing: Int? = null

    // Only the area under a successfully cleared widget, never a full screenshot.
    // The sample is used on the main thread and never written to storage.
    private var previewOwner: Int? = null
    var previewWallpaper: Bitmap? = null
        private set

    fun rememberPreview(id: Int, crop: Bitmap, bounds: Rect) {
        val slice = Bitmap.createBitmap(crop, bounds.left, bounds.top, bounds.width(), bounds.height())
        val sample = try {
            slice.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            if (slice !== crop) slice.recycle()
        } ?: return
        val old = previewWallpaper
        previewWallpaper = sample
        previewOwner = id
        old?.recycle()
    }

    fun clearPreview(ids: IntArray? = null) {
        if (ids != null && previewOwner !in ids.toList()) return
        previewWallpaper?.recycle()
        previewWallpaper = null
        previewOwner = null
    }

    data class Marker(val id: Int, val shape: GlassPresentation.Shape, val cleared: Boolean)
    fun marker(id: Int, shape: GlassPresentation.Shape, cleared: Boolean) =
        LABEL + id + " · " + shape.name + if (cleared) " · capture" else ""
    fun parse(label: CharSequence?): Marker? {
        val text = label?.toString()?.takeIf { it.startsWith(LABEL) } ?: return null
        val parts = text.removePrefix(LABEL).split(" · ")
        if (parts.size !in 2..3 || (parts.size == 3 && parts[2] != "capture")) return null
        val id = parts[0].toIntOrNull() ?: return null
        val shape = GlassPresentation.Shape.entries.firstOrNull { it.name == parts[1] } ?: return null
        return Marker(id, shape, parts.size == 3)
    }

    fun redraw(context: Context, id: Int) { WidgetAppearance.refresh(context, id) }
    fun redrawSelected(context: Context) {
        WidgetAppearance.targets(context).filter { WidgetAppearance.isGlass(context, it.id) }.forEach { redraw(context, it.id) }
    }
}

/** Captures only when the default home screen is foreground and our cleared widget is visible. */
class ClockGlassService : AccessibilityService() {
    private data class Capture(val id: Int, val position: ClockGlass.Position, val steps: Int)
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { refreshVisibleClock() }
    private var pending: Capture? = null
    private var connected = false
    private var homePackage: String? = null
    private val failed = mutableMapOf<Int, Capture>()
    private var nextAllowedAt = 0L
    private val wallpapers by lazy { WallpaperManager.getInstance(this) }
    private val wallpaperListener = WallpaperManager.OnColorsChangedListener { _, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) {
            ClockGlass.clearPreview()
            finishCapture()
            val oldIds = ClockGlass.frames.keys.toList()
            ClockGlass.frames.clear()
            failed.clear()
            oldIds.forEach { ClockGlass.redraw(this, it) }
            scheduleRefresh()
        }
    }

    private val appearanceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        failed.clear()
        val materialIds = ClockGlass.frames.keys.filter { !WidgetAppearance.isGlass(this, it) }.toIntArray()
        materialIds.forEach { ClockGlass.frames.remove(it) }
        ClockGlass.clearPreview(materialIds)
        scheduleRefresh()
    }

    override fun onServiceConnected() {
        connected = true
        homePackage = resolveHomePackage()
        ClockGlass.active = true
        WidgetAppearance.prefs(this).registerOnSharedPreferenceChangeListener(appearanceListener)
        ClockGlass.redrawSelected(this)
        wallpapers.addOnColorsChangedListener(wallpaperListener, handler)
        scheduleRefresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!connected) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || homePackage == null)
            homePackage = resolveHomePackage()
        // Ignore content changes from other apps without scanning their node trees.
        if (event.packageName?.toString() != homePackage || homePackage == null) return
        if (pending == null) scheduleRefresh()
    }

    override fun onInterrupt() {
        finishCapture()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        ClockGlass.active = false
        ClockGlass.clearPreview()
        WidgetAppearance.prefs(this).unregisterOnSharedPreferenceChangeListener(appearanceListener)
        handler.removeCallbacksAndMessages(null)
        wallpapers.removeOnColorsChangedListener(wallpaperListener)
        val oldIds = ClockGlass.frames.keys.toList()
        ClockGlass.frames.clear()
        finishCapture()
        (oldIds + WidgetAppearance.targets(this).filter { WidgetAppearance.isGlass(this, it.id) }.map { it.id }).distinct().forEach { ClockGlass.redraw(this, it) }
        return super.onUnbind(intent)
    }

    private fun scheduleRefresh() {
        if (!connected) return
        handler.removeCallbacks(refresh)
        val cooldown = nextAllowedAt - android.os.SystemClock.uptimeMillis()
        handler.postDelayed(refresh, maxOf(850L, cooldown))
    }

    private fun resolveHomePackage(): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    private fun visibleClocks(clearedOnly: Boolean = false): Map<Int, ClockGlass.Position> {
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return emptyMap()
        val launcher = resolveHomePackage() ?: return emptyMap()
        val root = rootInActiveWindow ?: return emptyMap()
        if (root.packageName?.toString() != launcher) return emptyMap()
        val viewport = Rect().also(root::getBoundsInScreen)
        val manager = AppWidgetManager.getInstance(this)
        val result = mutableMapOf<Int, ClockGlass.Position>()
        val nodes = ArrayDeque<AccessibilityNodeInfo>()
        nodes.add(root)
        while (nodes.isNotEmpty()) {
            val node = nodes.removeFirst()
            if (!node.isVisibleToUser) continue
            val marker = ClockGlass.parse(node.contentDescription)
            if (marker != null &&
                manager.getAppWidgetInfo(marker.id)?.provider?.packageName == packageName &&
                WidgetAppearance.isGlass(this, marker.id) &&
                (!clearedOnly || marker.cleared)) {
                val bounds = Rect().also(node::getBoundsInScreen)
                if (bounds.width() >= 24 && bounds.height() >= 24 && viewport.contains(bounds)) {
                    result[marker.id] = ClockGlass.Position(launcher, bounds, marker.shape)
                }
                continue
            }
            repeat(node.childCount) { index -> node.getChild(index)?.let(nodes::addLast) }
        }
        return result
    }

    private fun refreshVisibleClock() {
        if (!connected || pending != null) return
        val request = visibleClocks().entries.map { (id, position) ->
            Capture(id, position, WidgetAppearance.blur(this, id))
        }.firstOrNull { request ->
            val cached = ClockGlass.frames[request.id]
            (cached == null || cached.position != request.position || cached.steps != request.steps) && failed[request.id] != request
        } ?: return
        pending = request
        nextAllowedAt = android.os.SystemClock.uptimeMillis() + 1800L
        ClockGlass.clearing = request.id
        ClockGlass.redraw(this, request.id)
        handler.postDelayed({ capture(request) }, 200L)
        handler.postDelayed({ if (pending === request) finishCapture() }, 1200L)
    }

    private fun capture(request: Capture) {
        if (pending !== request) return
        if (visibleClocks(clearedOnly = true)[request.id] != request.position) {
            finishCapture()
            return
        }
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                try {
                    if (pending !== request || WidgetAppearance.blur(this@ClockGlassService, request.id) != request.steps || visibleClocks(clearedOnly = true)[request.id] != request.position) return
                    val screen = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return
                    try {
                        val bounds = request.position.bounds
                        val screenBounds = Rect(0, 0, screen.width, screen.height)
                        if (!screenBounds.contains(bounds)) return
                        val radius = GlassPresentation.radius(this@ClockGlassService, request.position.shape, bounds.width().toFloat(), bounds.height().toFloat())
                        val lensSize = ClockGlassImage.LENS_SIZE_DP * resources.displayMetrics.density
                        val area = ClockGlassImage.captureBounds(bounds, screenBounds, lensSize)
                        val crop = Bitmap.createBitmap(screen, area.left, area.top, area.width(), area.height())
                        try {
                            val widget = Rect(bounds).apply { offset(-area.left, -area.top) }
                            ClockGlass.frames[request.id] = ClockGlass.Frame(request.position,
                                ClockGlassImage.render(crop, widget, radius, lensSize, request.steps,
                                    WidgetRaster.budgetPixels(this@ClockGlassService) / 4,
                                    GlassPresentation.rimInset(this@ClockGlassService, request.position.shape)), request.steps)
                            // A preview failure must not invalidate a successfully rendered widget.
                            runCatching { ClockGlass.rememberPreview(request.id, crop, widget) }
                        } finally {
                            if (crop !== screen) crop.recycle()
                        }
                    } finally {
                        screen.recycle()
                    }
                } catch (_: RuntimeException) {
                    // A rejected or invalid capture must leave the Material fallback usable.
                } finally {
                    buffer.close()
                    if (pending === request) finishCapture()
                }
            }

            override fun onFailure(errorCode: Int) {
                if (pending === request) finishCapture()
            }
            })
        } catch (_: RuntimeException) {
            if (pending === request) finishCapture()
        }
    }

    private fun finishCapture() {
        val request = pending ?: return
        pending = null
        ClockGlass.clearing = null
        ClockGlass.redraw(this, request.id)
        val cached = ClockGlass.frames[request.id]
        if (cached == null || cached.position != request.position || cached.steps != request.steps) failed[request.id] = request
        scheduleRefresh()
    }
}

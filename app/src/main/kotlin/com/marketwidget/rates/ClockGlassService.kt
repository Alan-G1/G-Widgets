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
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

internal object ClockGlass {
    private const val LABEL = "G•Widgets glass · "
    data class Position(val launcher: String, val bounds: Rect, val shape: GlassPresentation.Shape)
    data class Frame(val position: Position, val bitmap: Bitmap, val steps: Int,
                     val rim: ClockGlassImage.Rim? = null)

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
    private val handler = Handler(Looper.getMainLooper())
    private var refreshAt = Long.MAX_VALUE
    private val refresh = Runnable {
        refreshAt = Long.MAX_VALUE
        refreshVisibleWidgets()
    }
    private var pending: GlassCaptureQueue.Request? = null
    private var connected = false
    private var homePackage: String? = null
    private val queue = GlassCaptureQueue()
    private var nextAllowedAt = 0L
    private val wallpapers by lazy { WallpaperManager.getInstance(this) }
    private val wallpaperListener = WallpaperManager.OnColorsChangedListener { _, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) {
            ClockGlass.clearPreview()
            finishCapture()
            val oldIds = ClockGlass.frames.keys.toList()
            ClockGlass.frames.clear()
            GlassBitmapCache.shared.clear()
            queue.reset()
            oldIds.forEach { ClockGlass.redraw(this, it) }
            scheduleRefresh()
        }
    }

    private val appearanceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        queue.reset()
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
        // A window transition can also mean leaving home. Recheck the root,
        // but never traverse an unrelated app's accessibility tree.
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            (event.packageName?.toString() != homePackage || homePackage == null)) return
        if (pending == null) scheduleRefresh(100L)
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
        refreshAt = Long.MAX_VALUE
        queue.reset()
        wallpapers.removeOnColorsChangedListener(wallpaperListener)
        val oldIds = ClockGlass.frames.keys.toList()
        ClockGlass.frames.clear()
        GlassBitmapCache.shared.clear()
        finishCapture()
        (oldIds + WidgetAppearance.targets(this).filter { WidgetAppearance.isGlass(this, it.id) }.map { it.id }).distinct().forEach { ClockGlass.redraw(this, it) }
        return super.onUnbind(intent)
    }

    private fun scheduleRefresh(delay: Long = 100L) {
        if (!connected) return
        val at = SystemClock.uptimeMillis() + delay.coerceAtLeast(0L)
        // Frequent launcher content/clock events must not indefinitely postpone a scan.
        if (at >= refreshAt) return
        handler.removeCallbacks(refresh)
        refreshAt = at
        handler.postAtTime(refresh, at)
    }

    private fun resolveHomePackage(): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    /** Null means home is not active; an empty map means home has no visible Glass markers. */
    private fun visibleWidgets(clearedOnly: Boolean = false): Map<Int, ClockGlass.Position>? {
        if (!getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked) return null
        val launcher = homePackage ?: resolveHomePackage()?.also { homePackage = it } ?: return null
        val root = rootInActiveWindow ?: return null
        if (root.packageName?.toString() != launcher) return null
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

    private fun refreshVisibleWidgets() {
        if (!connected || pending != null) return
        val visible = visibleWidgets()
        if (visible == null) {
            queue.leaveHome()
            return // Resume on the next launcher/window event; no background polling.
        }
        // Also detect a changed palette on returning to home if an OEM
        // does not deliver the resource configuration callback promptly.
        WidgetPaletteMonitor.checkSoon(applicationContext)
        val now = SystemClock.uptimeMillis()
        val requests = visible.map { (id, position) ->
            GlassCaptureQueue.Request(id, position, WidgetAppearance.blur(this, id))
        }
        val needsFrame: (GlassCaptureQueue.Request) -> Boolean = { candidate ->
            val cached = ClockGlass.frames[candidate.id]
            cached == null || cached.position != candidate.position || cached.steps != candidate.steps
        }
        val request = queue.select(requests, now, needsFrame)
        if (request == null || now < nextAllowedAt) {
            // Recheck moving widgets as soon as their stability window expires,
            // rather than waiting for the idle scan. Failed captures retain backoff.
            if (visible.isNotEmpty() || WidgetAppearance.targets(this).any { WidgetAppearance.isGlass(this, it.id) }) {
                val readyAt = queue.nextReadyAt(requests, needsFrame)
                val delay = if (readyAt == null) 1500L
                    else (maxOf(readyAt, nextAllowedAt) - now).coerceIn(50L, 1500L)
                scheduleRefresh(delay)
            }
            return
        }
        pending = request
        ClockGlass.clearing = request.id
        val clearDeadline = now + 850L
        handler.postDelayed({ if (pending === request) finishCapture() }, 2400L)
        try {
            ClockGlass.redraw(this, request.id)
            handler.postDelayed({ capture(request, clearDeadline) }, 150L)
        } catch (_: RuntimeException) {
            finishCapture()
        }
    }

    private fun capture(request: GlassCaptureQueue.Request, clearDeadline: Long) {
        if (pending !== request) return
        if (WidgetAppearance.blur(this, request.id) != request.steps ||
            visibleWidgets()?.get(request.id) != request.position) {
            finishCapture()
            return
        }
        if (visibleWidgets(clearedOnly = true)?.get(request.id) != request.position) {
            // RemoteViews may need more than one frame to apply on a busy launcher.
            if (SystemClock.uptimeMillis() < clearDeadline)
                handler.postDelayed({ capture(request, clearDeadline) }, 100L)
            else finishCapture()
            return
        }
        // AOSP limits screenshot requests to one per 333 ms. Measure the
        // cooldown from the actual call (not the start of clearing RemoteViews).
        nextAllowedAt = SystemClock.uptimeMillis() + 500L
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val buffer = result.hardwareBuffer
                try {
                    if (pending !== request || WidgetAppearance.blur(this@ClockGlassService, request.id) != request.steps || visibleWidgets(clearedOnly = true)?.get(request.id) != request.position) return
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
                            val surface = ClockGlassImage.renderSurface(crop, widget, radius, lensSize, request.steps,
                                WidgetRaster.budgetPixels(this@ClockGlassService) / 4,
                                GlassPresentation.rimInset(this@ClockGlassService, request.position.shape))
                            ClockGlass.frames[request.id] = ClockGlass.Frame(request.position, surface.bitmap, request.steps, surface.rim)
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
        val cached = ClockGlass.frames[request.id]
        queue.complete(request, cached != null && cached.position == request.position && cached.steps == request.steps,
            SystemClock.uptimeMillis())
        try {
            ClockGlass.redraw(this, request.id)
        } finally {
            scheduleRefresh()
        }
    }
}

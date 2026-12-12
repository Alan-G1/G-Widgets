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
        makePreview(crop, bounds)?.let { publishPreview(id, it) }
    }

    /** Pure bitmap operation; may be called on the rendering executor. */
    fun makePreview(crop: Bitmap, bounds: Rect): Bitmap? {
        val slice = Bitmap.createBitmap(crop, bounds.left, bounds.top, bounds.width(), bounds.height())
        return try {
            slice.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            if (slice !== crop) slice.recycle()
        }
    }

    /** Main thread only: replace the preview atomically with the accepted frame. */
    fun publishPreview(id: Int, sample: Bitmap) {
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
        WidgetAppearance.glassIds(context).forEach { redraw(context, it) }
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
    // At most one render is in flight, even if its capture timed out. The
    // executor releases its idle thread; no new service or persistent worker.
    private val renderer = java.util.concurrent.ThreadPoolExecutor(0, 1, 15L,
        java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue<Runnable>(1))
    private var rendering = false
    private data class RenderedCapture(val surface: ClockGlassImage.Surface, val preview: Bitmap?)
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
        if (materialIds.isNotEmpty()) GlassBitmapCache.shared.clear()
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
        (oldIds + WidgetAppearance.glassIds(this)).distinct().forEach { ClockGlass.redraw(this, it) }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        connected = false
        renderer.shutdown()
        super.onDestroy()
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
    private fun visibleWidgets(clearedOnly: Boolean = false,
                               cleared: MutableMap<Int, ClockGlass.Position>? = null): Map<Int, ClockGlass.Position>? {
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
                    val position = ClockGlass.Position(launcher, bounds, marker.shape)
                    result[marker.id] = position
                    if (marker.cleared) cleared?.put(marker.id, position)
                }
                continue
            }
            repeat(node.childCount) { index -> node.getChild(index)?.let(nodes::addLast) }
        }
        return result
    }

    private fun refreshVisibleWidgets() {
        if (!connected || pending != null || rendering) return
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
            if (visible.isNotEmpty() || WidgetAppearance.glassIds(this).isNotEmpty()) {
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
        val cleared = mutableMapOf<Int, ClockGlass.Position>()
        if (WidgetAppearance.blur(this, request.id) != request.steps ||
            visibleWidgets(cleared = cleared)?.get(request.id) != request.position) {
            finishCapture()
            return
        }
        if (cleared[request.id] != request.position) {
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
                var submitted = false
                try {
                    // All access to the launcher tree and widget preferences stays
                    // on the main thread. Never process a rejected screenshot.
                    if (!isCurrent(request) || rendering) return
                    val bounds = Rect(request.position.bounds)
                    val radius = GlassPresentation.radius(this@ClockGlassService, request.position.shape,
                        bounds.width().toFloat(), bounds.height().toFloat())
                    val lensSize = ClockGlassImage.LENS_SIZE_DP * resources.displayMetrics.density
                    val budget = WidgetRaster.budgetPixels(this@ClockGlassService) / 4
                    val rimInset = GlassPresentation.rimInset(this@ClockGlassService, request.position.shape)
                    rendering = true
                    renderer.execute {
                        var rendered: RenderedCapture? = null
                        try {
                            val screen = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                            if (screen != null) {
                                try {
                                    val screenBounds = Rect(0, 0, screen.width, screen.height)
                                    if (screenBounds.contains(bounds)) {
                                        val area = ClockGlassImage.captureBounds(bounds, screenBounds, lensSize)
                                        val crop = Bitmap.createBitmap(screen, area.left, area.top, area.width(), area.height())
                                        try {
                                            val widget = Rect(bounds).apply { offset(-area.left, -area.top) }
                                            val surface = ClockGlassImage.renderSurface(crop, widget, radius, lensSize,
                                                request.steps, budget, rimInset)
                                            val preview = runCatching { ClockGlass.makePreview(crop, widget) }.getOrNull()
                                            rendered = RenderedCapture(surface, preview)
                                        } finally {
                                            if (crop !== screen) crop.recycle()
                                        }
                                    }
                                } finally { screen.recycle() }
                            }
                        } catch (_: RuntimeException) {
                            // Keep fallback usable after a failed render.
                        } finally {
                            buffer.close()
                            val completed = rendered
                            // Use the main executor, not the service's cancellable
                            // handler queue: unbind must not lose completion cleanup.
                            mainExecutor.execute { completeRender(request, completed) }
                        }
                    }
                    submitted = true
                } catch (_: RuntimeException) {
                    rendering = false
                } finally {
                    if (!submitted) {
                        buffer.close()
                        if (pending === request) finishCapture()
                    }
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

    private fun isCurrent(request: GlassCaptureQueue.Request): Boolean =
        connected && pending === request &&
            WidgetAppearance.blur(this, request.id) == request.steps &&
            visibleWidgets(clearedOnly = true)?.get(request.id) == request.position

    private fun completeRender(request: GlassCaptureQueue.Request, rendered: RenderedCapture?) {
        rendering = false
        try {
            if (rendered != null && isCurrent(request)) {
                val surface = rendered.surface
                ClockGlass.frames[request.id] = ClockGlass.Frame(request.position,
                    surface.bitmap, request.steps, surface.rim)
                rendered.preview?.let { ClockGlass.publishPreview(request.id, it) }
            } else {
                // A moved/deleted widget, wallpaper change, timeout or disconnected
                // service invalidates the result. These bitmaps were never published.
                rendered?.surface?.bitmap?.recycle()
                rendered?.preview?.recycle()
            }
        } finally {
            if (pending === request) finishCapture()
            else scheduleRefresh()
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

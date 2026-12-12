package com.marketwidget.rates

import android.graphics.Bitmap
import android.util.LruCache

/** Shared byte-limited cache for derived Glass textures. Never recycle an evicted
 * bitmap: RemoteViews, a preview drawable or another renderer may still hold it. */
internal class GlassBitmapCache(maxBytes: Int) {
    private data class Key(val base: Bitmap, val variant: Any)
    private val cache = object : LruCache<Key, Bitmap>(maxBytes) {
        // Count the retained source conservatively, even if several variants share it.
        override fun sizeOf(key: Key, value: Bitmap): Int =
            (key.base.allocationByteCount.toLong() +
                if (key.base === value) 0L else value.allocationByteCount.toLong())
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }
    fun get(base: Bitmap, variant: Any): Bitmap? =
        cache.get(Key(base, variant))?.takeUnless { it.isRecycled }
    fun put(base: Bitmap, variant: Any, image: Bitmap) {
        cache.put(Key(base, variant), image)
    }
    fun clear() = cache.evictAll()
    internal fun bytes() = cache.size()

    companion object {
        // Limit derived images, not live widget frames. Evicting a live frame
        // would force needless screen capture and could cause capture thrashing.
        val shared = GlassBitmapCache(16 * 1024 * 1024)
    }
}

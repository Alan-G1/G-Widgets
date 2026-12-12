package com.marketwidget.rates

import android.graphics.Bitmap
import android.util.LruCache

/** Shared byte-limited cache for derived Glass textures. Never recycle an evicted
 * bitmap: RemoteViews, a preview drawable or another renderer may still hold it. */
internal class GlassBitmapCache(maxBytes: Int) {
    private data class Key(val base: Bitmap, val variant: Any)
    private data class Entry(val image: Bitmap, val bytes: Int)
    private val cache = object : LruCache<Key, Entry>(maxBytes) {
        // LruCache requires a stable size for the entire lifetime of an entry.
        override fun sizeOf(key: Key, value: Entry): Int = value.bytes
    }
    fun get(base: Bitmap, variant: Any): Bitmap? =
        if (base.isRecycled) null else cache.get(Key(base, variant))?.image?.takeUnless { it.isRecycled }
    fun put(base: Bitmap, variant: Any, image: Bitmap) {
        if (base.isRecycled || image.isRecycled) return
        // Count the retained source conservatively, even if several variants share it.
        val bytes = (base.allocationByteCount.toLong() +
            (if (base === image) 0L else image.allocationByteCount.toLong()))
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        cache.put(Key(base, variant), Entry(image, bytes))
    }
    fun clear() = cache.evictAll()
    internal fun bytes() = cache.size()

    companion object {
        // Limit derived images, not live widget frames. Evicting a live frame
        // would force needless screen capture and could cause capture thrashing.
        val shared = GlassBitmapCache(16 * 1024 * 1024)
    }
}

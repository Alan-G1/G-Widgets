package com.marketwidget.rates

import android.graphics.Bitmap
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassBitmapCacheTest {
    @Test fun evictsByBytesWithoutRecyclingPublishedImages() {
        val base = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        val a = base.copy(Bitmap.Config.ARGB_8888, true)
        val b = base.copy(Bitmap.Config.ARGB_8888, true)
        val limit = base.allocationByteCount + a.allocationByteCount
        val cache = GlassBitmapCache(limit)
        cache.put(base, "a", a)
        assertSame(a, cache.get(base, "a"))
        cache.put(base, "b", b)
        assertNull(cache.get(base, "a"))
        assertSame(b, cache.get(base, "b"))
        assertTrue(cache.bytes() <= limit)
        cache.clear()
        assertEquals(0, cache.bytes())
        assertFalse(a.isRecycled)
        assertFalse(b.isRecycled)
        assertFalse(base.isRecycled)
    }

    @Test fun evictionAccountingSurvivesRecycledInput() {
        val base = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        val image = base.copy(Bitmap.Config.ARGB_8888, true)
        val cache = GlassBitmapCache(64 * 1024)
        cache.put(base, "a", image)
        assertTrue(cache.bytes() > 0)
        base.recycle()
        assertNull(cache.get(base, "a"))
        cache.clear()
        assertEquals(0, cache.bytes())
        assertFalse(image.isRecycled)
    }
}

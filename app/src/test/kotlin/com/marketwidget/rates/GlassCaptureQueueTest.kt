package com.marketwidget.rates

import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GlassCaptureQueueTest {
    private fun request(id: Int = 1, x: Int = 0, width: Int = 100, steps: Int = 4,
                        shape: GlassPresentation.Shape = GlassPresentation.Shape.WIDGET) =
        GlassCaptureQueue.Request(id, ClockGlass.Position("launcher", Rect(x, 0, x + width, 80), shape), steps)

    @Test fun movementAndResizeMustSettleForEveryGlassShape() {
        for (shape in GlassPresentation.Shape.entries) {
            val queue = GlassCaptureQueue()
            val old = request(shape = shape)
            val moving = request(x = 100, shape = shape)
            val moved = request(x = 200, shape = shape)
            val resized = request(x = 200, width = 140, shape = shape)
            val needs: (GlassCaptureQueue.Request) -> Boolean = { it != old }
            assertNull(queue.select(listOf(old), 0, needs))
            assertNull(queue.select(listOf(moving), 1000, needs))
            assertNull(queue.select(listOf(moved), 1400, needs))
            assertNull(queue.select(listOf(moved), 1649, needs))
            assertEquals(moved, queue.select(listOf(moved), 1650, needs))
            assertNull(queue.select(listOf(resized), 2100, needs))
            assertEquals(resized, queue.select(listOf(resized), 2350, needs))
        }
    }

    @Test fun failedCaptureRetriesWithoutStarvingOtherWidgets() {
        val queue = GlassCaptureQueue()
        val weather = request()
        val clock = request(id = 2)
        val visible = listOf(weather, clock)
        var clockCaptured = false
        val needs: (GlassCaptureQueue.Request) -> Boolean = { it != clock || !clockCaptured }
        assertNull(queue.select(visible, 0, needs))
        assertEquals(weather, queue.select(visible, 250, needs))
        queue.complete(weather, false, 700)
        assertEquals(clock, queue.select(visible, 2500, needs))
        clockCaptured = true
        queue.complete(clock, true, 2500)
        assertNull(queue.select(visible, 2699, needs))
        assertEquals(weather, queue.select(visible, 2700, needs))
        queue.complete(weather, false, 2700)
        assertNull(queue.select(visible, 6699, needs))
        assertEquals(weather, queue.select(visible, 6700, needs))
        queue.complete(weather, true, 6700)
        assertNull(queue.select(visible, 8000) { false })
    }

    @Test fun newPositionAndBlurDoNotInheritOldFailure() {
        val queue = GlassCaptureQueue()
        val old = request()
        val changed = request(x = 150, steps = 10)
        queue.select(listOf(old), 0) { true }
        assertEquals(old, queue.select(listOf(old), 250) { true })
        queue.complete(old, false, 700)
        assertNull(queue.select(listOf(changed), 800) { true })
        assertEquals(changed, queue.select(listOf(changed), 1050) { true })
    }

    @Test fun leavingHomeRequiresFreshStableObservation() {
        val queue = GlassCaptureQueue()
        val item = request()
        queue.select(listOf(item), 0) { true }
        queue.leaveHome()
        assertNull(queue.select(listOf(item), 9000) { true })
        assertEquals(item, queue.select(listOf(item), 9250) { true })
        assertNull(queue.select(emptyList(), 10000) { true })
        assertNull(queue.select(listOf(item), 11000) { true })
    }

    @Test fun schedulesFollowUpAtStabilityDeadlineInsteadOfIdleInterval() {
        val queue = GlassCaptureQueue()
        val item = request()
        val visible = listOf(item)
        assertNull(queue.select(visible, 1000) { true })
        assertEquals(1250L, queue.nextReadyAt(visible) { true }!!)
        assertNull(queue.select(visible, 1249) { true })
        assertEquals(item, queue.select(visible, 1250) { true })
        queue.complete(item, false, 1300)
        assertEquals(3300L, queue.nextReadyAt(visible) { true }!!)
        assertNull(queue.nextReadyAt(visible) { false })
    }

    @Test fun repeatedFailuresKeepRetryDelayBounded() {
        val queue = GlassCaptureQueue()
        val item = request()
        queue.select(listOf(item), 0) { true }
        var now = 250L
        for (delay in listOf(2000L, 4000L, 8000L, 16000L, 30000L, 30000L)) {
            assertEquals(item, queue.select(listOf(item), now) { true })
            queue.complete(item, false, now)
            assertNull(queue.select(listOf(item), now + delay - 1) { true })
            now += delay
        }
        assertEquals(item, queue.select(listOf(item), now) { true })
    }
}

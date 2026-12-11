package com.marketwidget.rates

/** Main-thread policy shared by all Glass widget families. No screenshot or launcher access here. */
internal class GlassCaptureQueue {
    data class Request(val id: Int, val position: ClockGlass.Position, val steps: Int)
    private data class Observation(val request: Request, val since: Long)
    private data class Failure(val request: Request, val count: Int, val retryAt: Long)
    private val observed = mutableMapOf<Int, Observation>()
    private val failures = mutableMapOf<Int, Failure>()

    fun select(visible: List<Request>, now: Long, needsFrame: (Request) -> Boolean): Request? {
        val ids = visible.mapTo(mutableSetOf()) { it.id }
        observed.keys.retainAll(ids)
        failures.keys.retainAll(ids)
        for (request in visible) {
            if (observed[request.id]?.request != request)
                observed[request.id] = Observation(request, now)
            if (failures[request.id]?.request != request || !needsFrame(request))
                failures.remove(request.id)
        }
        return visible.asSequence().filter { request ->
            needsFrame(request) &&
                now - (observed[request.id]?.since ?: now) >= STABLE_MS &&
                now >= (failures[request.id]?.retryAt ?: 0L)
        }.minByOrNull { failures[it.id]?.count ?: 0 }
    }

    /** Earliest useful follow-up scan; null means all visible frames are current. */
    fun nextReadyAt(visible: List<Request>, needsFrame: (Request) -> Boolean): Long? =
        visible.asSequence().filter(needsFrame).mapNotNull { request ->
            val observation = observed[request.id]?.takeIf { it.request == request }
                ?: return@mapNotNull null
            maxOf(observation.since + STABLE_MS,
                failures[request.id]?.takeIf { it.request == request }?.retryAt ?: 0L)
        }.minOrNull()

    fun complete(request: Request, success: Boolean, now: Long) {
        if (success) {
            failures.remove(request.id)
            return
        }
        if (observed[request.id]?.request != request) return
        val previous = failures[request.id]?.takeIf { it.request == request }?.count ?: 0
        val count = (previous + 1).coerceAtMost(5)
        val delay = (2000L shl (count - 1)).coerceAtMost(30_000L)
        failures[request.id] = Failure(request, count, now + delay)
    }

    fun leaveHome() { observed.clear() }
    fun reset() { observed.clear(); failures.clear() }

    companion object {
        const val STABLE_MS = 250L
    }
}

package com.music.bitchord.widget

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Folds a burst of widget refreshes into one render.
 *
 * A skip publishes widget state four to six times within about a second, and
 * each render used to run in full. Calls that arrive while one is waiting
 * join it; calls that arrive mid-render queue exactly one more. The renders
 * read the snapshot when they run, so the last call is never lost.
 */
internal class CoalescedRefresh(private val scope: CoroutineScope) {
    private val pending = AtomicBoolean(false)
    private val running = Mutex()

    fun request(render: suspend () -> Unit) {
        if (!pending.compareAndSet(false, true)) return
        scope.launch {
            delay(SETTLE_MS)
            running.withLock {
                pending.set(false)
                render()
            }
        }
    }

    private companion object {
        // Short enough that a play/pause tap still reads as immediate.
        const val SETTLE_MS = 120L
    }
}

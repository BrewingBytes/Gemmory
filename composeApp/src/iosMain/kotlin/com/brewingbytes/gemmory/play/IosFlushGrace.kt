package com.brewingbytes.gemmory.play

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * [FlushGrace] on iOS (gemmory-ios.md OV-5): the canvas's `ON_STOP` save flush runs inside `beginBackgroundTask`, so
 * iOS doesn't suspend the app before the placements reach the disk. The task ends once the flush completes, or when
 * iOS's time runs out (iOS asks the expiration handler to end it); whichever comes first ends it, once.
 *
 * [begin] and [end] are UIKit's by default; tests pass their own. [begin] returns the task id, or
 * [UIBackgroundTaskInvalid] when iOS gives no time (the flush still runs, as before).
 */
class IosFlushGrace(
    private val scope: CoroutineScope,
    private val begin: (name: String, onExpired: () -> Unit) -> ULong = { name, onExpired ->
        UIApplication.sharedApplication.beginBackgroundTaskWithName(name, expirationHandler = onExpired)
    },
    private val end: (ULong) -> Unit = { UIApplication.sharedApplication.endBackgroundTask(it) },
) : FlushGrace {
    override fun hold(flush: Deferred<Unit>) {
        if (flush.isCompleted) return
        var task = UIBackgroundTaskInvalid
        var ended = false
        // Both run on the main thread: the expiration handler and the coroutine below (scope is the app's, on Main).
        val finish = {
            if (!ended && task != UIBackgroundTaskInvalid) {
                ended = true
                end(task)
            }
        }
        task = begin(NAME, finish)
        if (task == UIBackgroundTaskInvalid) return
        scope.launch {
            try {
                flush.await()
            } finally {
                finish()
            }
        }
    }

    companion object {
        /** The task's name in the debugger and iOS's logs. */
        const val NAME = "save canvas"
    }
}

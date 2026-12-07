package com.brewingbytes.gemmory.play

import kotlinx.coroutines.Deferred

/**
 * Time to finish the save flush when the app goes to the background (gemmory-ios.md OV-5): the canvas's `ON_STOP`
 * writes unsaved placements and the view at once, and [hold] keeps the app running until that write is done.
 * Android: none needed, a stopped process keeps running. iOS: `beginBackgroundTask` around the write, since iOS
 * suspends an app soon after it leaves the screen.
 */
fun interface FlushGrace {
    /** Keeps the app awake until [flush] completes (or the platform's time runs out). Called on the main thread. */
    fun hold(flush: Deferred<Unit>)

    companion object {
        val None = FlushGrace { }
    }
}

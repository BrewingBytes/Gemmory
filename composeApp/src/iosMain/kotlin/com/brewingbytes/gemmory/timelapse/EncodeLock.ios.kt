package com.brewingbytes.gemmory.timelapse

import platform.Foundation.NSRecursiveLock

internal actual fun EncodeLock(): EncodeLock = object : EncodeLock {
    private val lock = NSRecursiveLock()

    override fun <T> locked(block: () -> T): T {
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }
}

package com.brewingbytes.gemmory.sync

import platform.Foundation.NSRecursiveLock

internal actual fun SyncLock(): SyncLock = object : SyncLock {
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

package com.brewingbytes.gemmory.sync

/**
 * A re-entrant lock for short, non-suspending sections that more than one thread touches: `EncodeManager`'s job table
 * and state flows, `RemotePictures`' snapshot and running check. Android: the JVM monitor; iOS: `NSRecursiveLock`.
 */
internal interface SyncLock {
    fun <T> locked(block: () -> T): T
}

internal expect fun SyncLock(): SyncLock

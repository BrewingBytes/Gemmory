package com.brewingbytes.gemmory.sync

internal actual fun SyncLock(): SyncLock = object : SyncLock {
    override fun <T> locked(block: () -> T): T = synchronized(this) { block() }
}

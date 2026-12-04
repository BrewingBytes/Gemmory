package com.brewingbytes.gemmory.timelapse

internal actual fun EncodeLock(): EncodeLock = object : EncodeLock {
    override fun <T> locked(block: () -> T): T = synchronized(this) { block() }
}

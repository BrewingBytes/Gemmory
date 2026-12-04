package com.brewingbytes.gemmory.timelapse

/**
 * A re-entrant lock for [EncodeManager]'s short, non-suspending sections (the job table and the state flows), which
 * the encode thread, the job's completion handler and the UI touch. Android: the JVM monitor; iOS: `NSRecursiveLock`.
 */
internal interface EncodeLock {
    fun <T> locked(block: () -> T): T
}

internal expect fun EncodeLock(): EncodeLock

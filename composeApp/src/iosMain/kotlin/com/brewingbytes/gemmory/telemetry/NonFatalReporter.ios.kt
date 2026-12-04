package com.brewingbytes.gemmory.telemetry

import platform.Foundation.NSLog

/*
 * The console until Crashlytics (Stage 2, eng D15). Each line is NSLog's format itself, with its percent signs
 * doubled: a Kotlin String passed as a vararg for `%@` isn't an Objective-C object, and NSLog crashed reading it.
 */

/** With its causes: a wrapper such as `FaceFinderException` says where, its cause says what. */
internal actual fun logNonFatal(error: Throwable) =
    log("Gemmory non-fatal: " + generateSequence(error) { it.cause }.take(5).joinToString(" <- "))

internal actual fun logKey(key: String, value: String) = log("Gemmory key $key=$value")

internal actual fun logEvent(line: String) = log("Gemmory $line")

internal fun log(line: String) = NSLog(line.replace("%", "%%"))

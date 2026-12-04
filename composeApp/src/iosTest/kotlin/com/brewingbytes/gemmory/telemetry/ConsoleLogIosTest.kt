package com.brewingbytes.gemmory.telemetry

import kotlin.test.Test

/**
 * The console logger until Crashlytics: NSLog used to get a Kotlin String as a `%@` vararg and crash the app on the
 * first non-fatal (Vision's warm-up, T65: SIGSEGV in NSLog). Percent signs and format specifiers must come out as text.
 */
class ConsoleLogIosTest {
    @Test
    fun anyLineIsLoggedWithoutCrashing() {
        logNonFatal(IllegalStateException("face detection warm-up failed: 100% %@ %s %d"))
        logKey("canvas", "photo-%@")
        logEvent("photo_started 50%")
    }
}

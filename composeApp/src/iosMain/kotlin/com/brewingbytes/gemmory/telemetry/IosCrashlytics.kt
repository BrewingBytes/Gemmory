package com.brewingbytes.gemmory.telemetry

import co.touchlab.crashkios.crashlytics.FIRCheckLinkDependencies
import co.touchlab.crashkios.crashlytics.FIRCrashlyticsRecordHandledException
import co.touchlab.crashkios.crashlytics.FIRCrashlyticsSetCustomValue
import co.touchlab.crashkios.crashlytics.FIRStackFrameWithAddress
import co.touchlab.crashkios.crashlytics.tryFIRCLSExceptionRecordNSException
import com.rickclephas.kmp.nsexceptionkt.core.causes
import com.rickclephas.kmp.nsexceptionkt.core.getFilteredStackTraceAddresses
import com.rickclephas.kmp.nsexceptionkt.core.wrapUnhandledExceptionHook
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import kotlinx.cinterop.convert
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.Foundation.NSException
import platform.Foundation.NSNumber
import platform.darwin.NSUInteger

/**
 * Crashlytics on iOS (design D17: always on, under legitimate interest, no user ids; eng D15: CrashKiOS), as Android's
 * `CrashlyticsReporter`. Non-fatals and Kotlin crashes go with their Kotlin stack addresses, which the app's dSYM
 * symbolicates (`GemmoryKit` is linked statically), and a reason that [Redaction] has scrubbed of paths and URIs:
 * CrashKiOS's own calls send the message as it is, so these build the same records from its bindings. Firebase is
 * started by the Swift shell, and only in builds that send (`GemmoryApp.swift`).
 */
@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
class IosCrashlyticsReporter internal constructor() : NonFatalReporter {
    override fun report(error: Throwable) {
        FIRCrashlyticsRecordHandledException(
            KotlinCrash.name(error),
            KotlinCrash.reason(error),
            KotlinCrash.addresses(error).map { FIRStackFrameWithAddress(it.convert<NSUInteger>()) },
        )
    }

    override fun setKey(key: String, value: String) = FIRCrashlyticsSetCustomValue(key, value)

    companion object {
        /**
         * The reporter, with an uncaught Kotlin exception recorded as a fatal crash before the process ends (CrashKiOS's
         * hook, with the scrubbed reason). Call once, after Firebase has started.
         */
        fun start(): IosCrashlyticsReporter {
            FIRCheckLinkDependencies()
            wrapUnhandledExceptionHook { error ->
                // Persisted before returning, so the process may end right after (CrashKiOS's sendFatalException).
                tryFIRCLSExceptionRecordNSException(KotlinCrashException(error))
            }
            return IosCrashlyticsReporter()
        }
    }
}

/** What a Kotlin throwable sends: its class, the scrubbed reason with its causes, and its stack with theirs. */
internal object KotlinCrash {
    fun name(error: Throwable): String = error::class.qualifiedName ?: error::class.simpleName ?: "kotlin.Throwable"

    /** The message, then a "Caused by: Class: message" line per cause (as nsexception-kt writes it), scrubbed. */
    fun reason(error: Throwable): String = Redaction.scrub(
        buildString {
            error.message?.let(::append)
            for (cause in error.causes) {
                if (isNotEmpty()) appendLine()
                append("Caused by: ").append(name(cause))
                cause.message?.let { append(": ").append(it) }
            }
        },
    )

    /** The throwable's frames without its constructor's, then each cause's frames not shared with it. */
    fun addresses(error: Throwable): List<Long> {
        val own = error.getFilteredStackTraceAddresses()
        return own + error.causes.flatMap { it.getFilteredStackTraceAddresses(true, own) }
    }
}

/** An NSException that carries a Kotlin throwable's stack, which Crashlytics records as the crash. */
@OptIn(UnsafeNumber::class, ExperimentalForeignApi::class)
private class KotlinCrashException(error: Throwable) : NSException(KotlinCrash.name(error), KotlinCrash.reason(error), null) {
    private val returnAddresses: List<NSNumber> =
        KotlinCrash.addresses(error).map { NSNumber(unsignedInteger = it.convert<NSUInteger>()) }

    override fun callStackReturnAddresses(): List<*> = returnAddresses
}

/** Thrown on purpose by [crashKotlinSoon]. */
class ForcedKotlinCrash : IllegalStateException("forced Kotlin crash (eng D15 check)")

/**
 * The forced Kotlin crash (eng D15's check; `-firebase -crash-kotlin` in a Debug build, README → iOS): an uncaught
 * exception from Kotlin code on the main thread 3 s after launch. Crashlytics should show it on the next launch with
 * this file and line once the dSYM is uploaded.
 */
fun crashKotlinSoon() {
    CoroutineScope(Dispatchers.Main).launch {
        delay(3_000)
        throw ForcedKotlinCrash()
    }
}

package com.brewingbytes.gemmory.play

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import platform.UIKit.UIBackgroundTaskInvalid
import kotlin.test.Test
import kotlin.test.assertEquals

/** The `ON_STOP` flush inside `beginBackgroundTask` (OV-5): the task ends only after the write, and only once. */
@OptIn(ExperimentalCoroutinesApi::class)
class IosFlushGraceTest {
    private val scope = TestScope(UnconfinedTestDispatcher())
    private val events = mutableListOf<String>()
    private var expire: () -> Unit = {}
    private var nextTask = 7UL

    private val grace = IosFlushGrace(
        scope,
        begin = { name, onExpired ->
            events += "begin $name"
            expire = onExpired
            nextTask
        },
        end = { events += "end $it" },
    )

    @Test
    fun theTaskEndsAfterTheFlushCompletes() {
        val flush = CompletableDeferred<Unit>()
        grace.hold(flush)
        assertEquals(listOf("begin ${IosFlushGrace.NAME}"), events, "the task is open while the write runs")
        events += "written"
        flush.complete(Unit)
        assertEquals(listOf("begin ${IosFlushGrace.NAME}", "written", "end 7"), events)
    }

    @Test
    fun iosTakingTheTimeBackEndsItOnceAndTheFlushStillFinishes() {
        val flush = CompletableDeferred<Unit>()
        grace.hold(flush)
        expire()
        flush.complete(Unit)
        expire()
        assertEquals(listOf("begin ${IosFlushGrace.NAME}", "end 7"), events)
    }

    @Test
    fun aFlushAlreadyDoneOrNoTimeGivenOpensNothingToEnd() {
        grace.hold(CompletableDeferred(Unit))
        assertEquals(emptyList(), events)
        nextTask = UIBackgroundTaskInvalid
        val flush = CompletableDeferred<Unit>()
        grace.hold(flush)
        flush.complete(Unit)
        assertEquals(listOf("begin ${IosFlushGrace.NAME}"), events)
    }
}

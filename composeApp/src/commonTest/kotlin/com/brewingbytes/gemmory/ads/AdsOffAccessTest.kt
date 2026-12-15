package com.brewingbytes.gemmory.ads

import com.brewingbytes.gemmory.policy.Allowance
import com.brewingbytes.gemmory.policy.ConsumeResult
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.Entitlements
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.Spent
import com.brewingbytes.gemmory.storage.MemoryFileStore
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** iOS's [PlayerAccess] before Stage 3: Android's ads-off mode (#203), on the same ledger and inventory files. */
@OptIn(ExperimentalCoroutinesApi::class)
class AdsOffAccessTest {
    private val files = MemoryFileStore().apply {
        dirs += StorageLayout.LEDGER
        dirs += "inventory"
    }
    private val clock = DayClock({ NOON_2026_12_03 }) { TimeZone.UTC }

    private fun TestScope.access(): AdsOffAccess {
        val policy = StandardTestDispatcher(testScheduler)
        return AdsOffAccess(files, clock, backgroundScope, NonFatalReporter { throw it }, policy).also { runCurrent() }
    }

    @Test
    fun nothingIsLockedAndThereIsNoVip() = runTest {
        val access = access()
        assertFalse(access.adsOn)
        assertEquals(Entitlements.FREE, access.entitlements.value)
        assertTrue(access.unlocked.value.isEmpty())
        assertFalse(isLocked(locked = true, id = "cat", unlocked = access.unlocked.value, entitlements = access.entitlements.value, started = false, adsOn = access.adsOn))
    }

    @Test
    fun todaysFreeCanvasThenStartCanvasGivesTheOneAVideoWould() = runTest {
        val access = access()
        assertEquals(Allowance.Free, access.allowance.value)
        assertEquals(ConsumeResult.Ok(Spent.FREE, repeat = false), access.consume("draft-1"))
        assertEquals(Allowance.WatchVideo, access.allowance.value)
        assertEquals(ConsumeResult.NoneLeft, access.consume("draft-2"))

        access.grantCanvas()
        assertEquals(Allowance.Bonus, access.allowance.value)
        assertEquals(1, access.inventory.value.canvases)
        assertEquals(ConsumeResult.Ok(Spent.KEPT, repeat = false), access.consume("draft-2"))
        assertEquals(0, access.inventory.value.canvases)
    }

    @Test
    fun releaseGivesTheCanvasBack() = runTest {
        val access = access()
        access.consume("draft-1")
        access.release("draft-1")
        assertEquals(Allowance.Free, access.allowance.value)
    }

    @Test
    fun fillsAreFreeAndSpentOncePerUse() = runTest {
        val access = access()
        access.earnFills()
        assertEquals(3, access.inventory.value.fills)
        assertTrue(access.spend(Item.FILLS, "use-1"))
        assertTrue(access.spend(Item.FILLS, "use-1"), "a repeat takes nothing more")
        assertEquals(2, access.inventory.value.fills)
    }

    @Test
    fun theWhereFoundCanvasIsEarnedOncePerId() = runTest {
        val access = access()
        assertTrue(access.earnCanvasOnce("where-found"))
        assertFalse(access.earnCanvasOnce("where-found"), "a second answer earns nothing")
        assertEquals(1, access.inventory.value.canvases)
        assertFalse(access().earnCanvasOnce("where-found"), "nor does the next launch")
    }

    @Test
    fun itKeepsAndroidsFilesSoAPlayerOnBothNeverSeesTwoLayouts() = runTest {
        val access = access()
        access.consume("draft-1")
        access.earnFills()
        assertNotNull(files.read(StorageLayout.LEDGER_DAILY))
        assertNotNull(files.read(StorageLayout.INVENTORY))

        // A second instance (the next launch) reads them back.
        val next = access()
        assertEquals(Allowance.WatchVideo, next.allowance.value)
        assertEquals(3, next.inventory.value.fills)
    }

    private companion object {
        const val NOON_2026_12_03 = 1_796_299_200_000L
    }
}

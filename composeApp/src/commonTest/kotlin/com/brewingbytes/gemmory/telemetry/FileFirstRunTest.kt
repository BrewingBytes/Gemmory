package com.brewingbytes.gemmory.telemetry

import com.brewingbytes.gemmory.policy.FirstRunAsk
import com.brewingbytes.gemmory.policy.FirstRunCodec
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.storage.MemoryFileStore
import com.brewingbytes.gemmory.storage.MemoryStore
import com.brewingbytes.gemmory.storage.StorageLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** iOS's launch funnel and T56 (Stage 2, T65): Android's `FirstRun` rules over the common stores. */
class FileFirstRunTest {
    private val files = MemoryFileStore()
    private val marker = MemoryStore(StorageLayout.Prefs.NEW_PLAYER)
    private val streak = MemoryStore(StorageLayout.Prefs.STREAK)
    private val reported = mutableListOf<Throwable>()

    private fun launch(forceFresh: Boolean = false) = FileFirstRun(files, marker, streak, forceFresh) { reported += it }

    @Test
    fun aFreshInstallLogsFirstLaunchAndFirstGemOnceEach() {
        val run = launch()
        assertTrue(run.freshDisk)
        run.onFirstForeground(1_000)
        assertTrue(run.launchDue())
        assertFalse(run.launchDue())
        assertEquals(4_000L, run.gemPlaced(5_000))
        assertNull(run.gemPlaced(6_000))

        // The next launch: no longer fresh (the marker), and nothing is logged again.
        val next = launch()
        assertFalse(next.freshDisk)
        next.onFirstForeground(9_000)
        assertFalse(next.launchDue())
        assertNull(next.gemPlaced(9_500))
        assertTrue(reported.isEmpty())
    }

    @Test
    fun theFunnelLivesInTheTelemetryFolderAndTheMarkerAtTheFirstForegroundOnly() {
        val run = launch()
        assertFalse(marker.getBoolean("launched", false), "a process started in the background uses up nothing")
        assertFalse(files.exists(StorageLayout.FIRST_RUN_FILE))
        run.onFirstForeground(1_000)
        assertTrue(marker.getBoolean("launched", false))
        assertTrue(files.exists(StorageLayout.FIRST_RUN_FILE))
        assertTrue(StorageLayout.TELEMETRY in StorageLayout.iosNeverBackedUp)
    }

    @Test
    fun aRestoredOrPlayedPhoneIsNotFresh() {
        fun notFresh(what: String, seed: () -> Unit) {
            files.files.clear()
            files.dirs.clear()
            marker.edit { clear() }
            streak.edit { clear() }
            seed()
            val run = launch()
            assertFalse(run.freshDisk, what)
            run.onFirstForeground(1_000)
            assertFalse(run.launchDue(), what)
            assertNull(run.gemPlaced(2_000), what)
            assertEquals(FirstRunAsk.No, run.firstRunAsk(analyticsGranted = true, seed = 1, firstFinish = true), what)
        }
        notFresh("a canvas") { files.mkdirs("${StorageLayout.BUNDLED_CANVASES}/starter") }
        notFresh("achievements") {
            files.mkdirs("achievements")
            files.writeAtomic(StorageLayout.ACHIEVEMENTS, byteArrayOf(1))
        }
        notFresh("a streak") { streak.edit { putInt("length", 3) } }
        notFresh("the marker") { marker.edit { putBoolean("launched", true) } }
    }

    @Test
    fun anEmptyKindFolderIsNoCanvas() {
        files.mkdirs(StorageLayout.PHOTO_CANVASES)
        assertTrue(launch().freshDisk)
    }

    @Test
    fun whereFoundIsDecidedOnceAndAnsweredOnce() {
        val run = launch().apply { onFirstForeground(1_000) }
        assertTrue(run.whereFoundDue())
        val ask = assertIs<FirstRunAsk.Show>(run.firstRunAsk(analyticsGranted = true, seed = 7, firstFinish = true))
        assertEquals(WhereFoundAnswer.order(7), ask.order)
        assertFalse(run.whereFoundDue())
        assertTrue(run.whereFoundOpen())
        run.whereFoundShown()

        // The row survives a restart until it's answered.
        val next = launch()
        assertTrue(next.whereFoundOpen())
        assertTrue(next.whereFoundAnswered(WhereFoundAnswer.FRIEND))
        assertFalse(next.whereFoundAnswered(WhereFoundAnswer.VIDEO))
        assertFalse(launch().whereFoundOpen())
        assertEquals(FirstRunAsk.No, launch().firstRunAsk(analyticsGranted = true, seed = 7, firstFinish = true))
    }

    @Test
    fun noQuestionWithoutConsentOrPastTheFirstFinish() {
        val denied = launch().apply { onFirstForeground(1_000) }
        assertEquals(FirstRunAsk.No, denied.firstRunAsk(analyticsGranted = false, seed = 1, firstFinish = true))
        assertFalse(denied.whereFoundDue(), "decided once: never asked later")

        files.files.clear()
        files.dirs.clear()
        marker.edit { clear() }
        val later = launch().apply { onFirstForeground(1_000) }
        assertEquals(FirstRunAsk.No, later.firstRunAsk(analyticsGranted = true, seed = 1, firstFinish = false))
    }

    @Test
    fun aDecisionThatDidNotSaveShowsNothingAndIsReported() {
        val run = launch().apply { onFirstForeground(1_000) }
        files.failWrites = true
        assertEquals(FirstRunAsk.SaveFailed, run.firstRunAsk(analyticsGranted = true, seed = 1, firstFinish = true))
        assertTrue(reported.any { it.message == "T56 decision not saved" })
        assertFalse(run.whereFoundOpen())
    }

    @Test
    fun aDamagedFileIsReportedAndReadsAsNoFunnel() {
        files.mkdirs(StorageLayout.TELEMETRY)
        files.writeAtomic(StorageLayout.FIRST_RUN_FILE, FirstRunCodec.MAGIC + byteArrayOf(0, 1, 2, 3, 4, 5))
        marker.edit { putBoolean("launched", true) }
        val run = launch()
        assertFalse(run.launchDue())
        assertEquals(1, reported.size)
    }

    @Test
    fun forceFreshCountsAPlayedPhoneAsFresh() {
        marker.edit { putBoolean("launched", true) }
        val run = launch(forceFresh = true)
        assertTrue(run.freshDisk)
        run.onFirstForeground(1_000)
        assertTrue(run.launchDue())
    }
}

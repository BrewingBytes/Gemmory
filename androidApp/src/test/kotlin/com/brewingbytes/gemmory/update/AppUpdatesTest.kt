package com.brewingbytes.gemmory.update

import com.brewingbytes.gemmory.ads.FakePrefs
import com.brewingbytes.gemmory.policy.UpdateAction
import com.brewingbytes.gemmory.review.ReviewPrefs
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The launch update check (1.0.10) against a fake Play: what it starts, logs and remembers, and when the app closes. */
class AppUpdatesTest {
    private val prefs = ReviewPrefs(FakePrefs())
    private val events = mutableListOf<AnalyticsEvent>()
    private var required: Int? = null
    private val today = 20_000L

    private class FakeGateway(var update: PlayUpdate?, var accepts: Boolean = true) : UpdateGateway {
        val started = mutableListOf<UpdateAction>()
        var completed = 0

        override suspend fun check() = update

        override fun start(kind: UpdateAction): Boolean {
            started += kind
            return accepts
        }

        override fun completeFlexible() {
            completed++
        }
    }

    private fun play(
        available: Boolean = true,
        inProgress: Boolean = false,
        downloaded: Boolean = false,
        version: Int? = 33,
        stale: Int? = 0,
        immediate: Boolean = true,
    ) = PlayUpdate(available, inProgress, downloaded, version, stale, immediate, flexibleAllowed = true)

    private fun updates(gateway: UpdateGateway) = AppUpdates(
        gateway,
        prefs,
        object : Analytics {
            override fun log(event: AnalyticsEvent) {
                events += event
            }
        },
        installed = 32,
        required = { required },
        today = { today },
    )

    @Test
    fun belowTheMinimumTheFullScreenUpdateStartsAndBackingOutClosesTheApp() = runTest {
        required = 33
        val gateway = FakeGateway(play())
        val updates = updates(gateway)
        updates.onLaunch()
        assertEquals(listOf(UpdateAction.IMMEDIATE), gateway.started)
        assertEquals(listOf(AnalyticsEvent("update_prompted", mapOf("kind" to "immediate"))), events)
        assertTrue(updates.onResult(ok = false, failed = false), "declined: the app closes")
        assertEquals(AnalyticsEvent("update_declined", mapOf("kind" to "immediate")), events.last())
        assertFalse(updates.onResult(ok = false, failed = false), "one result per flow")
    }

    @Test
    fun aPlayFailureNeverLocksAnyoneOut() = runTest {
        required = 33
        val updates = updates(FakeGateway(play()))
        updates.onLaunch()
        assertFalse(updates.onResult(ok = false, failed = true))
        assertEquals(1, events.size, "no declined event")
    }

    @Test
    fun theGentleSheetIsRememberedAndItsDeclineKeepsTheAppOpen() = runTest {
        val gateway = FakeGateway(play(stale = 5))
        val updates = updates(gateway)
        updates.onLaunch()
        assertEquals(listOf(UpdateAction.FLEXIBLE), gateway.started)
        assertEquals(today, prefs.updateSheetDay)
        assertFalse(updates.onResult(ok = false, failed = false))
        assertEquals(AnalyticsEvent("update_declined", mapOf("kind" to "flexible")), events.last())
        updates(gateway).onLaunch()
        assertEquals(1, gateway.started.size, "not again within a week")
    }

    @Test
    fun aDownloadedUpdateInstallsAndAnInterruptedForcedOneResumes() = runTest {
        val downloaded = FakeGateway(play(downloaded = true))
        updates(downloaded).onLaunch()
        assertEquals(1, downloaded.completed)
        assertTrue(downloaded.started.isEmpty())

        val resumed = FakeGateway(play(available = false, inProgress = true))
        val updates = updates(resumed)
        updates.onResume()
        assertEquals(listOf(UpdateAction.IMMEDIATE), resumed.started)
        assertTrue(updates.onResult(ok = false, failed = false))
        assertTrue(events.none { it.name == "update_prompted" }, "a resume isn't a new prompt")
    }

    @Test
    fun nothingWhenPlayCantTellOrRefuses() = runTest {
        required = 33
        updates(FakeGateway(null)).onLaunch()
        val refusing = FakeGateway(play(), accepts = false)
        val updates = updates(refusing)
        updates.onLaunch()
        assertTrue(events.isEmpty())
        assertFalse(updates.onResult(ok = false, failed = false))
        assertNull(prefs.updateSheetDay)
    }
}

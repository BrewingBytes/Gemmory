package com.brewingbytes.gemmory.policy

import kotlin.test.Test
import kotlin.test.assertEquals

/** When the gallery asks Play to update the app (1.0.10). */
class AppUpdatePolicyTest {
    private val day = 20_000L

    private fun decide(
        installed: Int = 32,
        available: Int? = 33,
        required: Int? = null,
        stale: Int? = 0,
        immediate: Boolean = true,
        flexible: Boolean = true,
        last: Long? = null,
        today: Long = day,
    ) = AppUpdatePolicy.decide(installed, available, required, stale, immediate, flexible, last, today)

    @Test
    fun nothingWithoutANewerBuild() {
        assertEquals(UpdateAction.NONE, decide(available = null, required = 40))
        assertEquals(UpdateAction.NONE, decide(available = 32, required = 40, stale = 30))
    }

    @Test
    fun belowTheMinimumIsForcedWhenPlayOffersEnough() {
        assertEquals(UpdateAction.IMMEDIATE, decide(required = 33))
        assertEquals(UpdateAction.IMMEDIATE, decide(required = 33, available = 35, last = day))
        // Play still offers a build below the minimum (a staged rollout): forcing it would only loop.
        assertEquals(UpdateAction.NONE, decide(required = 34, available = 33))
        // At or above the minimum: not forced.
        assertEquals(UpdateAction.NONE, decide(installed = 33, available = 34, required = 33))
    }

    @Test
    fun aForcedUpdatePlayWontRunFullScreenFallsBackToTheSheetEveryLaunch() {
        assertEquals(UpdateAction.FLEXIBLE, decide(required = 33, immediate = false, last = day))
        assertEquals(UpdateAction.NONE, decide(required = 33, immediate = false, flexible = false))
    }

    @Test
    fun theGentleSheetWaitsThreeDaysAndThenAWeek() {
        assertEquals(UpdateAction.NONE, decide(stale = 2))
        assertEquals(UpdateAction.NONE, decide(stale = null))
        assertEquals(UpdateAction.FLEXIBLE, decide(stale = 3))
        assertEquals(UpdateAction.NONE, decide(stale = 10, last = day - 6))
        assertEquals(UpdateAction.FLEXIBLE, decide(stale = 10, last = day - 7))
        assertEquals(UpdateAction.NONE, decide(stale = 10, flexible = false))
    }
}

package com.brewingbytes.gemmory.nav

import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import kotlin.test.Test
import kotlin.test.assertEquals

/** The design D2 table, row by row (design system → iOS → Back). */
class EdgeSwipeTest {
    private val ref = CanvasRef(CanvasKind.BUNDLED, "starter")

    @Test
    fun theBackTableOfDesignD2() {
        val table = listOf(
            Route.Settings to true,
            Route.HowToPlay to true,
            Route.Crop to true,
            Route.Size to true,
            Route.Preview to true,
            Route.Streak("chip") to true,
            Route.Paywall to true,
            Route.Canvas(ref) to false,
            Route.StreakDay(ref, freshExit = true) to false,
            Route.Gallery to false,
        )
        for ((route, on) in table) assertEquals(on, EdgeSwipe.on(route, freshCompletion = false), "$route")
    }

    @Test
    fun aFreshCompletionHasNoSwipeAndTheStillHasOne() {
        assertEquals(false, EdgeSwipe.on(Route.Completion(ref, fresh = true), freshCompletion = true))
        assertEquals(true, EdgeSwipe.on(Route.Completion(ref, fresh = false), freshCompletion = false))
    }
}

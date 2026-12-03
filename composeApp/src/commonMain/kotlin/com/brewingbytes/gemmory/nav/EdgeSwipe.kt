package com.brewingbytes.gemmory.nav

/**
 * The iOS left-edge swipe per screen (design D2, design system → iOS → Back). iOS has no system back button, and a
 * swipe from the edge near the canvas would fight pan and paint, so it is off where the table says so. Android's
 * system back follows its own map (`MainActivity`): every screen, the canvas through its own `leave()`.
 */
object EdgeSwipe {
    /**
     * Whether a swipe from the left edge goes back on [route]. [freshCompletion]: the completion was reached by finishing
     * the picture just now (lights down, no way back for 5.05 s).
     */
    fun on(route: Route, freshCompletion: Boolean): Boolean = when (route) {
        // Nothing below it.
        Route.Gallery -> false
        // Pan and paint start at the edge too.
        is Route.Canvas -> false
        is Route.Completion -> !freshCompletion
        // Continue only.
        is Route.StreakDay -> false
        Route.Settings, Route.HowToPlay, Route.Paywall, Route.Crop, Route.Size, Route.Preview, is Route.Streak -> true
    }
}

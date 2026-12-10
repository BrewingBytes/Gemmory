package com.brewingbytes.gemmory.policy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HalfwayBreakTest {
    @Test
    fun theGemAcrossAMilestoneAsks() {
        assertEquals(50, HalfwayBreak.crossed(49, 50, 100))
        assertNull(HalfwayBreak.crossed(50, 51, 100), "already past")
        assertEquals(75, HalfwayBreak.crossed(74, 75, 100))
        assertEquals(50, HalfwayBreak.crossed(4, 5, 9), "an odd sheet: 5 of 9 is past half")
        assertEquals(75, HalfwayBreak.crossed(10, 80, 100), "a batch across both asks at the higher")
        assertNull(HalfwayBreak.crossed(40, 100, 100), "the finishing move is the completion's")
        assertNull(HalfwayBreak.crossed(60, 40, 100), "Start over goes down")
        assertNull(HalfwayBreak.crossed(0, 0, 0))
    }

    /** 1.1.2: the moments wait for the second session and keep the 3-minute gap; classic never allows them. */
    @Test
    fun theMomentsFollowTheNewRules() {
        val clock = FakeClock()
        var rules = AdRules.NEW
        val policy = AdPolicy(clock.day, object : StateStore<AdPolicyState> {
            var saved: AdPolicyState? = null

            override fun load() = saved

            override fun save(value: AdPolicyState) {
                saved = value
            }
        }) { rules }
        val free = Entitlements.FREE
        for (moment in listOf(AdMoment.HALFWAY, AdMoment.OPEN_STARTED_CANVAS)) {
            assertEquals(AdBlock.FIRST_SESSION, policy.blockFor(InterstitialContext(moment, free)), "$moment")
        }
        policy.onProcessStart()
        policy.onProcessStart()
        assertNull(policy.blockFor(InterstitialContext(AdMoment.HALFWAY, free)))
        policy.onInterstitialShown()
        assertEquals(AdBlock.TOO_SOON, policy.blockFor(InterstitialContext(AdMoment.OPEN_STARTED_CANVAS, free)))
        clock.now += AdPolicy.NEW_MIN_GAP_MS
        assertNull(policy.blockFor(InterstitialContext(AdMoment.OPEN_STARTED_CANVAS, free)))
        assertEquals(AdBlock.ADS_REMOVED, policy.blockFor(InterstitialContext(AdMoment.HALFWAY, Entitlements(removeAds = true))))
        rules = AdRules.CLASSIC
        assertEquals(AdBlock.WRONG_MOMENT, policy.blockFor(InterstitialContext(AdMoment.HALFWAY, free)))
    }
}

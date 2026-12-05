package com.brewingbytes.gemmory.policy

import com.brewingbytes.gemmory.save.Decoded
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The new rules (ad-moments C5, eng E1): fresh completions and canvas leaves, 3 min apart, 2 min after a rewarded ad. */
class AdPolicyNewRulesTest {
    private val clock = FakeClock()
    private val store = CodecStore(AdPolicyCodec::encode) { (AdPolicyCodec.decode(it) as? Decoded.Ok)?.value }
    private var rules = AdRules.NEW
    private val completion = InterstitialContext(AdMoment.LEAVE_FRESH_COMPLETION, Entitlements.FREE)
    private fun canvas(placed: Int, total: Int = 100, thisVisit: Int = 3) =
        InterstitialContext(AdMoment.LEAVE_CANVAS, Entitlements.FREE, leave = CanvasLeave(placed, total, thisVisit))

    private fun policy() = AdPolicy(clock.day, store) { rules }

    private class Row(val name: String, val expected: AdBlock?, val ctx: InterstitialContext, val setup: AdPolicy.(FakeClock) -> Unit = {})

    @Test
    fun everyRule() {
        val rows = listOf(
            // A fresh install, first process, no finish counted yet: the first session and 2nd-finish rules are gone.
            Row("first session, first finish", null, completion),
            Row("leaving a canvas at 50%", null, canvas(50)),
            Row("leaving a canvas at 49%", AdBlock.BELOW_HALF, canvas(49)),
            Row("1 of 3 is under half, 2 of 3 is over", AdBlock.BELOW_HALF, canvas(1, 3)),
            Row("2 of 3", null, canvas(2, 3)),
            Row("leaving at 80% with no gem this visit", AdBlock.NO_GEM, canvas(80, thisVisit = 0)),
            Row("leaving a finished canvas", AdBlock.WRONG_MOMENT, canvas(100)),
            Row("leaving an untouched canvas", AdBlock.WRONG_MOMENT, canvas(0, thisVisit = 0)),
            Row("a canvas leave without what the canvas knew", AdBlock.WRONG_MOMENT, completion.copy(moment = AdMoment.LEAVE_CANVAS)),
            Row("leaving a completion still", AdBlock.WRONG_MOMENT, completion.copy(moment = AdMoment.LEAVE_COMPLETION_STILL)),
            Row("on the play canvas", AdBlock.WRONG_MOMENT, completion.copy(moment = AdMoment.PLAY_CANVAS)),
            Row("share", AdBlock.WRONG_MOMENT, completion.copy(moment = AdMoment.SHARE)),
            Row("leaving a canvas while its progress share encodes", AdBlock.SHARING, canvas(60).copy(sharing = true)),
            Row("bonus watched on this completion", AdBlock.BONUS_WATCHED, completion.copy(bonusWatched = true)),
            Row("VIP", AdBlock.ADS_REMOVED, canvas(60).copy(entitlements = Entitlements(VipPlan.YEARLY))),
            Row("remove-ads", AdBlock.ADS_REMOVED, completion.copy(entitlements = Entitlements(removeAds = true))),
            Row("2:59 after the last pop-up ad", AdBlock.TOO_SOON, canvas(60)) { c -> onInterstitialShown(); c.now += 179_000 },
            Row("3:00 after the last pop-up ad", null, canvas(60)) { c -> onInterstitialShown(); c.advanceMinutes(3) },
            Row("1:59 after a rewarded ad", AdBlock.AFTER_REWARDED, completion) { c -> onRewardedShown(); c.now += 119_000 },
            Row("2:00 after a rewarded ad", null, completion) { c -> onRewardedShown(); c.advanceMinutes(2) },
            Row("no daily cap: the 9th today", null, completion) { c -> repeat(8) { onInterstitialShown(); c.advanceMinutes(3) } },
        )
        for (row in rows) {
            store.bytes = null
            clock.set("2026-12-05T10:00")
            val p = policy().apply { onProcessStart() }
            row.setup(p, clock)
            assertEquals(row.expected, p.blockFor(row.ctx), row.name)
        }
    }

    /** Eng E2: the new rules keep the classic counters current, so a rollback applies the old caps at once. */
    @Test
    fun aRollbackAppliesTheOldCapsAtOnce() {
        clock.set("2026-12-05T10:00")
        val p = policy().apply { onProcessStart() }
        assertNull(p.blockFor(completion), "new rules: first session allowed")
        rules = AdRules.CLASSIC
        assertEquals(AdBlock.FIRST_SESSION, p.blockFor(completion), "classic: the first session is back")

        rules = AdRules.NEW
        p.onProcessStart()
        repeat(4) { p.onInterstitialShown(); clock.advanceMinutes(10) }
        p.onPictureFinished()
        p.onPictureFinished()
        assertNull(p.blockFor(completion), "new rules: no daily cap")
        rules = AdRules.CLASSIC
        assertEquals(AdBlock.DAILY_CAP, p.blockFor(completion), "classic: today's 4 were counted under the new rules")
    }

    @Test
    fun aClockMovedBackBlocksOnlyForTheNewGap() {
        clock.set("2026-12-05T10:00")
        val p = policy().apply { onProcessStart() }
        p.onInterstitialShown()
        clock.now -= 3 * 24 * 3_600_000L
        assertEquals(AdBlock.TOO_SOON, p.blockFor(completion))
        clock.advanceMinutes(3)
        assertNull(p.blockFor(completion))
    }

    @Test
    fun canvasLeftBuckets() {
        val cases = mapOf(0 to "0", 1 to "1_24", 24 to "1_24", 25 to "25_49", 49 to "25_49", 50 to "50_74", 74 to "50_74", 75 to "75_99", 99 to "75_99", 100 to null)
        for ((placed, bucket) in cases) assertEquals(bucket, CanvasLeave(placed, 100, 0).bucket, "$placed of 100")
        assertEquals("1_24", CanvasLeave(1, 10_000, 1).bucket, "one gem of many is not 0")
        assertNull(CanvasLeave(0, 0, 0).bucket, "an empty grid")
    }
}

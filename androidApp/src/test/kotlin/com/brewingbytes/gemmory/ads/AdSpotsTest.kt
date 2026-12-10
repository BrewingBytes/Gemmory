package com.brewingbytes.gemmory.ads

import android.app.Activity
import com.brewingbytes.gemmory.policy.AdMoment
import com.brewingbytes.gemmory.policy.AdPlacement
import com.brewingbytes.gemmory.policy.AdRules
import com.brewingbytes.gemmory.policy.BonusPrize
import com.brewingbytes.gemmory.policy.CanvasLeave
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.Entitlements
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.Spin
import com.brewingbytes.gemmory.policy.SpotRules
import com.brewingbytes.gemmory.policy.VipPlan
import com.brewingbytes.gemmory.policy.WheelPrize
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.timelapse.EncodeState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.Executors
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The 1.0.7 ad spots and the rewarded interstitial (ad-spots.md) against a fake gateway (eng D3): what each spot pays
 * and when, what leaving a fresh completion shows, and the caps the intro counts toward. No SDK, no Activity used.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AdSpotsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_760_000_000_000L // 2025-10-09, a Thursday morning in Bucharest
    private val clock = DayClock({ now }) { TimeZone.of("Europe/Bucharest") }
    private val entitlements = MutableStateFlow(Entitlements.FREE)
    private val events = mutableListOf<AnalyticsEvent>()
    private val analytics = object : Analytics {
        override fun log(event: AnalyticsEvent) {
            events += event
        }
    }
    private val ref = CanvasRef(CanvasKind.BUNDLED, "starter")
    private val other = CanvasRef(CanvasKind.BUNDLED, "other")

    /** What a shown video does: watched to its reward, closed early, or failed to show. */
    private enum class Watch { EARNED, CLOSED_EARLY, FAILED }

    private class FakeGateway : AdGateway {
        val ready = MutableStateFlow<Set<AdSlot>>(emptySet())
        override val slotsReady: StateFlow<Set<AdSlot>> = ready
        val wanted = mutableSetOf<AdSlot>()
        var watch = Watch.EARNED
        var online = true
        val shown = mutableListOf<String>()
        var interstitialLoaded = true

        /** Runs while the video is up, before its reward: time passing during the watch. */
        var duringWatch: () -> Unit = {}

        override val sdkReady = true

        override fun online() = online

        override suspend fun ensureConsent(activity: Activity) = true

        override suspend fun start() = Unit

        override fun preloadRewarded() = Unit

        override suspend fun loadRewarded(): RewardedLoad = RewardedLoad.Loaded

        override fun showRewarded(activity: Activity, onEarned: () -> Unit, onClosed: (shown: Boolean) -> Unit) = false

        var preloads = 0

        override fun preloadInterstitial() {
            preloads++
        }

        override fun showInterstitial(activity: Activity, onShown: () -> Unit): Boolean {
            if (!interstitialLoaded) return false
            shown += "interstitial"
            onShown()
            return true
        }

        /** 1.0.9: [watch] FAILED reports a close without a show. */
        override fun showInterstitial(activity: Activity, onShown: () -> Unit, onClosed: (played: Boolean) -> Unit): Boolean {
            if (!interstitialLoaded) return false
            if (watch == Watch.FAILED) {
                onClosed(false)
                return true
            }
            showInterstitial(activity, onShown)
            onClosed(true)
            return true
        }

        override fun want(slot: AdSlot) {
            wanted += slot
        }

        override fun unwant(slot: AdSlot) {
            wanted -= slot
        }

        var showThread: String? = null

        override fun showSlot(activity: Activity, slot: AdSlot, onEarned: () -> Unit, onClosed: (shown: Boolean) -> Unit): Boolean {
            showThread = Thread.currentThread().name
            if (slot !in ready.value) return false
            ready.value -= slot
            shown += slot.name
            duringWatch()
            when (watch) {
                Watch.EARNED -> {
                    onEarned()
                    onClosed(true)
                }
                Watch.CLOSED_EARLY -> onClosed(true)
                Watch.FAILED -> onClosed(false)
            }
            return true
        }
    }

    /** The catalog's rules switch (ad-moments C1): the classic rules unless a test says otherwise. */
    private var rules = AdRules.CLASSIC

    private fun TestScope.monetization(): Monetization = Monetization(
        filesDir = tmp.root,
        clock = clock,
        unlocks = PictureUnlocks(FakePrefs()),
        scope = backgroundScope,
        policy = UnconfinedTestDispatcher(testScheduler),
        reporter = {},
        entitlements = entitlements,
        // The rules before ad-moments unless a test switches to the new ones (the "ad-moments" tests below).
        rules = { rules },
        // Every wheel lands on its first slice: the bonus's 2 fills, the gift's 2 fills (1.1.2).
        roll = { 0 },
        placementsOff = { placementsOff },
    )

    /** The catalog's `adsOff` (1.1.2): every placement on unless a test turns one off. */
    private var placementsOff = emptySet<AdPlacement>()

    private fun TestScope.spots(m: Monetization, gateway: AdGateway) =
        AndroidAdSpots(m, gateway, { FAKE_ACTIVITY }, analytics, backgroundScope)

    @Test
    fun theBonusFromTheFirstFinishOncePerCanvas() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        assertFalse(spots.bonusAllowed(ref), "no finish counted yet")
        m.onPictureFinished()
        assertTrue(spots.bonusAllowed(ref), "from the first finish (2026-12-10, was the 2nd: DR-D3)")
        spots.want(Spot.BONUS)
        assertEquals(setOf(AdSlot.BONUS), gateway.wanted)

        gateway.ready.value = setOf(AdSlot.BONUS)
        gateway.watch = Watch.CLOSED_EARLY
        assertEquals(SpotOutcome.ClosedEarly, spots.playBonus(ref))
        assertEquals(0, m.inventory.value.fills, "closed early pays nothing")

        gateway.ready.value = setOf(AdSlot.BONUS)
        gateway.watch = Watch.EARNED
        assertEquals(SpotOutcome.Granted(Spin(BonusPrize.FILLS_SMALL, Item.FILLS, 2)), spots.playBonus(ref))
        assertEquals(2, m.inventory.value.fills, "the surprise gift's first slice: 2 fills (1.1.2)")
        assertFalse(spots.bonusAllowed(ref), "once per canvas, ever")
        gateway.ready.value = setOf(AdSlot.BONUS)
        assertEquals(SpotOutcome.Gone, spots.playBonus(ref), "a second watch pays nothing more")
        assertEquals(2, m.inventory.value.fills)
        assertTrue(spots.takeBonusWatched(ref), "its exit blocks both interstitial formats")
        assertTrue(
            events.containsAll(
                listOf(AnalyticsEvent.rewardedOffered(Spot.BONUS.type), AnalyticsEvent.rewardedWatched(Spot.BONUS.type)),
            ),
        )
    }

    @Test
    fun aTapNeverWaitsForAVideo() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        repeat(2) { m.onPictureFinished() }
        assertEquals(SpotOutcome.NoVideo, spots.playBonus(ref), "expired at the tap: no wait (eng D4)")
        gateway.ready.value = setOf(AdSlot.BONUS)
        gateway.watch = Watch.FAILED
        assertEquals(SpotOutcome.NoVideo, spots.playBonus(ref), "failed to show")
        gateway.online = false
        assertEquals(SpotOutcome.Offline, spots.playBonus(ref))
        assertEquals(0, m.inventory.value.fills)
        assertFalse(spots.takeBonusWatched(ref), "no video seen, so the interstitial isn't blocked")
    }

    @Test
    fun todaysGiftOnceADayAfterAFirstFinish() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        assertFalse(spots.giftAllowed(), "nothing before a first finish (DR-D6)")
        m.onPictureFinished()
        assertTrue(spots.giftAllowed())
        assertTrue(spots.giftPopupDue())
        spots.giftPopupShown()
        assertFalse(spots.giftPopupDue(), "once a day, dismissed or not (DR-D5)")
        assertTrue(spots.giftAllowed(), "still in the Inventory sheet (DR-D7)")

        gateway.ready.value = setOf(AdSlot.GIFT)
        val outcome = assertIs<SpotOutcome.Granted>(spots.playGift())
        assertEquals(outcome.spin.amount, m.inventory.value.count(outcome.spin.item))
        assertFalse(spots.giftAllowed(), "opened today")

        now += 24 * 3_600_000L
        assertTrue(spots.giftAllowed(), "a new day")
        assertTrue(spots.giftPopupDue())
    }

    @Test
    fun sameAgainRepeatsTheSpinOnce() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        // A streak gift spin waiting, then spun.
        val spin = Spin(WheelPrize.PHOTO_CANVAS, Item.PHOTO_CANVAS, 1)
        gateway.ready.value = setOf(AdSlot.AGAIN)
        assertEquals(SpotOutcome.Granted(Spin(WheelPrize.PHOTO_CANVAS, Item.PHOTO_CANVAS, 1)), spots.playAgain(spin))
        gateway.ready.value = setOf(AdSlot.AGAIN)
        assertEquals(SpotOutcome.Gone, spots.playAgain(spin), "once per spin")
        assertEquals(1, m.inventory.value.canvases)
    }

    @Test
    fun vipSeesNoSpots() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val spots = spots(m, FakeGateway())
        repeat(2) { m.onPictureFinished() }
        entitlements.value = Entitlements(VipPlan.YEARLY)
        assertFalse(spots.bonusAllowed(ref))
        assertFalse(spots.giftAllowed())
    }

    @Test
    fun theRewardedInterstitialFirstThenTodaysInterstitial() = runTest(UnconfinedTestDispatcher()) {
        // A later cold start (the first session is over) and two finishes: an exit may show an ad.
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        repeat(2) { m.onPictureFinished() }
        var bonus = false
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, { bonus }, log = {}, main = EmptyCoroutineContext, now = { 0L })
        ads.onFreshCompletion()
        assertTrue(AdSlot.REWARDED_INTERSTITIAL in gateway.wanted)

        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertTrue(gateway.shown.isEmpty(), "the shell shows the intro, nothing plays yet")
        ads.introShown()
        assertEquals(IntroOutcome.WATCHED, ads.playIntro(FAKE_ACTIVITY))
        assertEquals(2, m.inventory.value.fills, "the surprise gift's first slice (1.1.2)")

        now += 9 * 60_000
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "the intro counted toward the 10-min gap")
        now += 60_000
        gateway.ready.value = emptySet()
        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "no rewarded interstitial: today's, under the caps")

        now += 10 * 60_000
        bonus = true
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "a bonus watched on that screen blocks both")
    }

    /**
     * 1.0.9 ads reminder (ads-reminder.md, design DR2/DR3, eng O1): only an ad that really played raises it; the gallery
     * decides once; a shown sheet uses the day, one not shown keeps it; a stale close never shows; the reward comes back.
     */
    @Test
    fun aPopUpAdThatPlayedRaisesTheReminderOnceADay() = runTest(UnconfinedTestDispatcher()) {
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        repeat(2) { m.onPictureFinished() }
        var elapsed = 0L
        var pricesAsked = 0
        val ads = Interstitials(
            m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext,
            preparePrices = { pricesAsked++ }, now = { elapsed },
        )
        ads.onFreshCompletion()
        assertEquals(1, pricesAsked, "prices load with the pop-up ad's preload (DR2)")

        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertEquals(null, ads.adClosed.value?.reward)
        assertEquals(ReminderTurn(sheet = false, reward = null), ads.takeReminder(pricesReady = false, free = true), "no prices yet: no sheet")
        assertNull(ads.takeReminder(pricesReady = true, free = true), "taken once")

        // The day wasn't used: the next ad's close shows it.
        now += 11 * 60_000
        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertEquals(ReminderTurn(sheet = true, reward = null), ads.takeReminder(pricesReady = true, free = true))

        // Once a day: an intro watched later today pays and leads with its reward, but no sheet.
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(IntroOutcome.WATCHED, ads.playIntro(FAKE_ACTIVITY))
        assertEquals(ReminderTurn(sheet = false, reward = Spin(BonusPrize.FILLS_SMALL, Item.FILLS, 2)), ads.takeReminder(pricesReady = true, free = true))

        // Tomorrow: again, unless the close is stale (the app was away) or the player isn't Free.
        now += 24 * 60 * 60_000L
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        ads.playIntro(FAKE_ACTIVITY)
        elapsed += Interstitials.REMINDER_FRESH_MS + 1
        assertEquals(false, ads.takeReminder(pricesReady = true, free = true)?.sheet, "a stale close never shows (O1)")
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        ads.playIntro(FAKE_ACTIVITY)
        assertEquals(false, ads.takeReminder(pricesReady = true, free = false)?.sheet, "VIP or Remove ads by now: no sheet")
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        ads.playIntro(FAKE_ACTIVITY)
        assertEquals(true, ads.takeReminder(pricesReady = true, free = true)?.sheet, "neither of those used the day")
    }

    @Test
    fun anAdThatNeverPlayedRaisesNoReminder() = runTest(UnconfinedTestDispatcher()) {
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        repeat(2) { m.onPictureFinished() }
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        gateway.watch = Watch.FAILED
        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertNull(ads.adClosed.value, "a failed interstitial show")
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(IntroOutcome.FAILED, ads.playIntro(FAKE_ACTIVITY))
        assertNull(ads.adClosed.value, "a failed intro video")
        gateway.watch = Watch.CLOSED_EARLY
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(IntroOutcome.CLOSED_EARLY, ads.playIntro(FAKE_ACTIVITY))
        assertEquals(AdClosed(0L, reward = null), ads.adClosed.value, "closed early: it played, no reward")
    }

    /** 1.0.8: the shell plays the intro from the app's background scope; AdMob throws unless it's shown on main. */
    @Test
    fun theIntroIsShownOnTheMainThreadWhoeverCallsIt() = runTest(UnconfinedTestDispatcher()) {
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        val main = Executors.newSingleThreadExecutor { Thread(it, "fake-main") }
        try {
            val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = main.asCoroutineDispatcher(), now = { 0L })
            gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
            assertEquals(IntroOutcome.WATCHED, ads.playIntro(FAKE_ACTIVITY))
            assertEquals("fake-main", gateway.showThread)
        } finally {
            main.shutdown()
        }
    }

    @Test
    fun anIntroClosedEarlyPaysNothingAndRemoveAdsSeesNeither() = runTest(UnconfinedTestDispatcher()) {
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        repeat(2) { m.onPictureFinished() }
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        gateway.watch = Watch.CLOSED_EARLY
        assertEquals(IntroOutcome.CLOSED_EARLY, ads.playIntro(FAKE_ACTIVITY))
        assertEquals(0, m.inventory.value.fills)

        entitlements.value = Entitlements(removeAds = true)
        gateway.wanted.clear()
        gateway.shown.clear()
        ads.onFreshCompletion()
        assertTrue(gateway.wanted.isEmpty(), "no request for a player who removed ads")
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertTrue(gateway.shown.isEmpty())
    }

    @Test
    fun theGiftDayIsTheTapDay() = runTest(UnconfinedTestDispatcher()) {
        // 23:59 in Bucharest; the video ends after midnight.
        now += (12 * 60 + 6) * 60_000L
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        m.onPictureFinished()
        val tapDay = m.today()
        gateway.ready.value = setOf(AdSlot.GIFT)
        gateway.duringWatch = { now += 2 * 60_000L }
        assertIs<SpotOutcome.Granted>(spots.playGift())
        assertTrue(SpotRules.giftId(tapDay) in m.inventory.value.rewarded, "paid as the tap's day's gift (ad-spots.md §4)")
        assertTrue(spots.giftAllowed(), "the new day's gift is still there")
    }

    @Test
    fun aGiftOrSameAgainNotWatchedPaysNothingAndStays() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        m.onPictureFinished()
        val spin = Spin(WheelPrize.FILLS_SMALL, Item.FILLS, 3)
        for (watch in listOf(Watch.CLOSED_EARLY, Watch.FAILED)) {
            gateway.watch = watch
            gateway.ready.value = setOf(AdSlot.GIFT, AdSlot.AGAIN)
            assertIs<SpotOutcome>(spots.playGift()).let { assertFalse(it is SpotOutcome.Granted, "$watch: the gift") }
            assertIs<SpotOutcome>(spots.playAgain(spin)).let { assertFalse(it is SpotOutcome.Granted, "$watch: same again") }
        }
        gateway.online = false
        assertEquals(SpotOutcome.Offline, spots.playGift())
        assertEquals(SpotOutcome.Offline, spots.playAgain(spin))
        assertEquals(0, m.inventory.value.fills + m.inventory.value.canvases + m.inventory.value.tokens)
        assertTrue(spots.giftAllowed(), "today's gift is still there")

        gateway.online = true
        gateway.watch = Watch.EARNED
        gateway.ready.value = setOf(AdSlot.AGAIN)
        assertEquals(SpotOutcome.Granted(spin), spots.playAgain(spin), "same again still pays once")
    }

    @Test
    fun removeAdsStillSeesTheSpots() = runTest(UnconfinedTestDispatcher()) {
        val m = monetization()
        val spots = spots(m, FakeGateway())
        repeat(2) { m.onPictureFinished() }
        entitlements.value = Entitlements(removeAds = true)
        assertTrue(spots.bonusAllowed(ref), "Remove ads removes the ads that play on their own, not the videos chosen")
        assertTrue(spots.giftAllowed())
    }

    @Test
    fun anOfferIsSeenOncePerMoment() = runTest(UnconfinedTestDispatcher()) {
        val spots = spots(monetization(), FakeGateway())
        val seen = { events.count { it == AnalyticsEvent.rewardedOfferSeen(Spot.GIFT.type) } }
        spots.seen(Spot.GIFT)
        spots.seen(Spot.GIFT)
        assertEquals(1, seen())
        spots.want(Spot.GIFT)
        spots.seen(Spot.GIFT)
        assertEquals(2, seen(), "a new moment after want()")
    }

    @Test
    fun aReturnWithoutTheAdReleasesTheCompletionsState() = runTest(UnconfinedTestDispatcher()) {
        monetization()
        val m = monetization()
        val gateway = FakeGateway()
        val spots = spots(m, gateway)
        repeat(2) { m.onPictureFinished() }
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, spots::takeBonusWatched, log = {}, now = { 0L })
        ads.onFreshCompletion()
        gateway.ready.value = setOf(AdSlot.BONUS)
        assertIs<SpotOutcome.Granted>(spots.playBonus(ref))
        // The reminder ask took this return: nothing stays wanted, and the watched bonus is forgotten.
        ads.leftWithoutAd(ref)
        assertFalse(AdSlot.REWARDED_INTERSTITIAL in gateway.wanted)
        assertFalse(spots.takeBonusWatched(ref))
    }

    private fun leave(placed: Int, total: Int = 100, thisVisit: Int = 1) = CanvasLeave(placed, total, thisVisit, 24, 24)

    private fun blocked(rule: String, moment: String = "leave_canvas") =
        AnalyticsEvent("interstitial_blocked", mapOf("rule" to rule, "moment" to moment, "rules" to "new"))

    /**
     * Ad-moments C5, F1, F2 (eng E4/E5/E11): under the new rules the first finish of the first session may show an ad;
     * leaving a canvas does at half done with a gem placed this visit; 3 minutes between pop-up ads; every leave logs
     * canvas_left, every blocked moment its rule.
     */
    @Test
    fun adMomentsTheFirstFinishAndLeavingACanvas() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })

        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "first session, no finish counted yet")
        assertEquals(
            AnalyticsEvent("interstitial_shown", mapOf("placement" to "interstitial", "moment" to "fresh_completion", "rules" to "new")),
            events.last(),
        )

        now += 2 * 60_000
        events.clear()
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(60)))
        assertEquals(listOf(blocked("too_soon")), events)
        ads.canvasLeft(ref, leave(60))
        assertEquals(AnalyticsEvent("canvas_left", mapOf("source" to "bundled", "size" to "starter", "progress" to "50_74")), events.last())

        now += 60_000
        events.clear()
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(49)))
        assertEquals(blocked("below_half"), events.last())
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(80, thisVisit = 0)))
        assertEquals(blocked("no_gem"), events.last())
        events.clear()
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(0, thisVisit = 0)))
        assertTrue(events.isEmpty(), "an untouched canvas is no ad moment")
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(50)), "never a plain interstitial on Back (D1)")
        assertEquals(blocked("not_loaded"), events.last())
        assertEquals(1, gateway.shown.size)
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(50)), "half done: the opt-in intro")
    }

    /**
     * 2026-12-10: after a fresh finish the plain interstitial goes first, the intro only when none is loaded; leaving a
     * canvas still offers only the intro; the classic rules keep the intro first.
     */
    @Test
    fun adMomentsThePlainInterstitialFirstAfterAFinish() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })

        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "both loaded: the plain one")
        assertEquals(listOf("interstitial"), gateway.shown)
        assertTrue(AdSlot.REWARDED_INTERSTITIAL in gateway.ready.value, "the intro stays loaded for a later leave")

        now += 3 * 60_000
        gateway.interstitialLoaded = false
        assertEquals(ReturnAd.INTRO, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "no plain one: the intro")

        now += 3 * 60_000
        events.clear()
        gateway.ready.value = emptySet()
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertEquals(blocked("not_loaded", moment = "fresh_completion"), events.last())

        gateway.interstitialLoaded = true
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(60)), "Back from a canvas: only the intro (D1)")
        assertEquals(1, gateway.shown.size)

        rules = AdRules.CLASSIC
        val classic = monetization()
        repeat(2) { classic.onPictureFinished() }
        val old = Interstitials(classic, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        now += 24 * 60 * 60_000L
        assertEquals(ReturnAd.INTRO, old.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "classic: the intro first, as before")
    }

    /** 1.1.2 (ad-placements.md): the halfway break, once per sheet per process, only when loaded, allowed and switched on. */
    @Test
    fun theHalfwayBreakPlaysItsLoadedAd() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        monetization()
        val first = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(first, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        ads.onGallery()
        assertTrue(AdSlot.HALFWAY in gateway.wanted && AdSlot.CANVAS_OPEN in gateway.wanted, "loaded on the gallery")
        ads.onCanvasOpened()
        assertFalse(AdSlot.HALFWAY in gateway.wanted, "nothing loads during play")

        assertFalse(ads.halfwayDue(ref))
        assertEquals(blocked("not_loaded", moment = "halfway"), events.last())
        gateway.ready.value = setOf(AdSlot.HALFWAY)
        assertTrue(ads.halfwayDue(ref))
        assertTrue(ads.playHalfway(FAKE_ACTIVITY, ref))
        assertEquals(listOf("HALFWAY"), gateway.shown)
        assertTrue(AnalyticsEvent.interstitialShown(AdMoment.HALFWAY, AdRules.NEW) in events)

        gateway.ready.value = setOf(AdSlot.HALFWAY)
        assertFalse(ads.halfwayDue(ref), "one break per sheet in a process")
        assertFalse(ads.halfwayDue(other), "the 3-minute gap")
        assertEquals(blocked("too_soon", moment = "halfway"), events.last())
        now += 3 * 60_000
        assertTrue(ads.halfwayDue(other))
        placementsOff = setOf(AdPlacement.HALFWAY)
        assertFalse(ads.halfwayDue(other), "the catalog turned it off")
        assertFalse(ads.playHalfway(FAKE_ACTIVITY, other), "switched off while the card was up")
        assertEquals(1, gateway.shown.size)
    }

    /** 1.1.2: the started-canvas ad, the first such open of a session, never in the first session. */
    @Test
    fun theCanvasOpenAdOnceASession() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val firstRun = Interstitials(monetization(), FakeGateway().apply { ready.value = setOf(AdSlot.CANVAS_OPEN) }, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        assertFalse(firstRun.beforeStartedCanvas(FAKE_ACTIVITY, ref), "not in the first session")
        assertEquals(blocked("first_session", moment = "canvas_open"), events.last())

        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        gateway.ready.value = setOf(AdSlot.CANVAS_OPEN)
        assertTrue(ads.beforeStartedCanvas(FAKE_ACTIVITY, ref))
        assertEquals(listOf("CANVAS_OPEN"), gateway.shown)
        now += 10 * 60_000
        gateway.ready.value = setOf(AdSlot.CANVAS_OPEN)
        assertFalse(ads.beforeStartedCanvas(FAKE_ACTIVITY, other), "once a session")
        ads.onGallery()
        assertFalse(AdSlot.CANVAS_OPEN in gateway.wanted, "not loaded again once used")

        entitlements.value = Entitlements(removeAds = true)
        val paid = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        assertFalse(paid.beforeStartedCanvas(FAKE_ACTIVITY, ref), "Remove ads")
        assertEquals(1, gateway.shown.size)
    }

    /** Ad-moments C3 (eng E7): a skipped intro is that exit's ad only; a video that plays starts the gap and the quiet. */
    @Test
    fun adMomentsASkippedIntroStartsNoGap() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })

        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(70)))
        ads.introShown()
        assertEquals(
            AnalyticsEvent("rewarded_offer_seen", mapOf("placement" to "rewarded_interstitial", "moment" to "leave_canvas", "rules" to "new")),
            events.last(),
        )
        // Skipped: the next exit may show one at once (the finish exit's plain interstitial here).
        gateway.ready.value = emptySet()
        assertEquals(ReturnAd.INTERSTITIAL, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))

        now += 3 * 60_000
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(70)))
        ads.introShown()
        assertEquals(IntroOutcome.WATCHED, ads.playIntro(FAKE_ACTIVITY))
        assertEquals("leave_canvas", events.first { it.name == "rewarded_watched" }.params["moment"])
        now += 2 * 60_000 + 30_000
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(70)), "the watched video started the 3-minute gap")
        assertEquals(blocked("too_soon"), events.last())
    }

    /** Ad-moments E9, E11, E6: no fill is logged; the last-moment check cancels; the gallery preloads under the new rules only. */
    @Test
    fun adMomentsNoFillTheLastMomentAndTheGalleryPreload() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })

        ads.onGallery()
        assertEquals(1, gateway.preloads)
        assertTrue(AdSlot.REWARDED_INTERSTITIAL in gateway.wanted)
        ads.onCanvasOpened()
        assertFalse(AdSlot.REWARDED_INTERSTITIAL in gateway.wanted, "nothing reloads during play")
        ads.onGallery()

        gateway.interstitialLoaded = false
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(90)))
        assertEquals(blocked("not_loaded"), events.last())

        gateway.interstitialLoaded = true
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(90), canShow = { false }), "the gallery is no longer on top")
        assertEquals(blocked("cancelled"), events.last())
        assertTrue(gateway.shown.isEmpty())

        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(90)))
        entitlements.value = Entitlements(removeAds = true)
        assertEquals(IntroOutcome.FAILED, ads.playIntro(FAKE_ACTIVITY), "bought Remove ads while the intro was up")
        assertTrue(gateway.shown.isEmpty())
        ads.onGallery()
        assertEquals(2, gateway.preloads, "no preload for a player without ads")

        entitlements.value = Entitlements.FREE
        rules = AdRules.CLASSIC
        ads.onGallery()
        assertEquals(2, gateway.preloads, "no gallery preload under the classic rules")
    }

    /** Ad-moments C1: the catalog's rollback applies at the next check; a leave is then no ad moment, with no event. */
    @Test
    fun adMomentsTheRollbackRestoresTheClassicRules() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })
        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(90)))
        rules = AdRules.CLASSIC
        assertEquals(IntroOutcome.FAILED, ads.playIntro(FAKE_ACTIVITY), "a rollback while the intro was up cancels its video")
        assertTrue(gateway.shown.isEmpty())
        gateway.ready.value = emptySet()
        events.clear()
        assertEquals(ReturnAd.NONE, ads.onLeftCanvas(FAKE_ACTIVITY, ref, leave(90)))
        assertTrue(events.isEmpty(), "a leave is no ad moment under the classic rules")
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref), "first session, under the classic caps")
        assertEquals(
            AnalyticsEvent("interstitial_blocked", mapOf("rule" to "first_session", "moment" to "fresh_completion", "rules" to "classic")),
            events.last(),
        )
        events.clear()
        ads.skippedFor(ref, AdMoment.LEAVE_FRESH_COMPLETION, "reminder_ask")
        assertTrue(events.isEmpty(), "first session under the classic caps: the ask took nothing")
        rules = AdRules.NEW
        ads.skippedFor(ref, AdMoment.LEAVE_FRESH_COMPLETION, "reminder_ask")
        assertEquals(blocked("reminder_ask", moment = "fresh_completion"), events.last(), "the new rules would have allowed it")
    }

    /** State-matrix cells (review): a fresh completion's last-moment cancel, its no-fill, and its intro cancelled. */
    @Test
    fun adMomentsAFreshCompletionsCancelNoFillAndIntroCancel() = runTest(UnconfinedTestDispatcher()) {
        rules = AdRules.NEW
        val m = monetization()
        val gateway = FakeGateway()
        val ads = Interstitials(m, gateway, { EncodeState.Idle }, analytics, log = {}, main = EmptyCoroutineContext, now = { 0L })

        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref, canShow = { false }))
        assertEquals(blocked("cancelled", moment = "fresh_completion"), events.last())
        gateway.interstitialLoaded = false
        assertEquals(ReturnAd.NONE, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        assertEquals(blocked("not_loaded", moment = "fresh_completion"), events.last())

        gateway.ready.value = setOf(AdSlot.REWARDED_INTERSTITIAL)
        assertEquals(ReturnAd.INTRO, ads.onLeftFreshCompletion(FAKE_ACTIVITY, ref))
        entitlements.value = Entitlements(removeAds = true)
        assertEquals(IntroOutcome.FAILED, ads.playIntro(FAKE_ACTIVITY))
        assertTrue(gateway.shown.isEmpty())
        assertEquals(0, m.inventory.value.fills, "no reward for a video that never played")
    }

    private companion object {
        val FAKE_ACTIVITY: Activity by lazy {
            sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").let { f ->
                f.isAccessible = true
                (f.get(null) as sun.misc.Unsafe).allocateInstance(Activity::class.java) as Activity
            }
        }
    }
}

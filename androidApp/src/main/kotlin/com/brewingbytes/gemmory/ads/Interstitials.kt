package com.brewingbytes.gemmory.ads

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import com.brewingbytes.gemmory.policy.AdBlock
import com.brewingbytes.gemmory.policy.AdMoment
import com.brewingbytes.gemmory.policy.AdRules
import com.brewingbytes.gemmory.policy.CanvasLeave
import com.brewingbytes.gemmory.policy.EarnSource
import com.brewingbytes.gemmory.policy.InterstitialContext
import com.brewingbytes.gemmory.policy.Spin
import com.brewingbytes.gemmory.policy.SpotRules
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.timelapse.EncodeState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/** What leaving a fresh completion did (1.0.7). */
enum class ReturnAd {
    /** Nothing: a rule blocked it, or no ad was loaded. */
    NONE,

    /** Today's interstitial showed (the fallback when no rewarded interstitial is loaded). */
    INTERSTITIAL,

    /** The rewarded interstitial is ready: the shell shows its intro sheet ([introShown], [playIntro]). */
    INTRO,
}

/** How the rewarded interstitial's video ended (1.0.9): only a video that really played raises the ads reminder. */
enum class IntroOutcome {
    /** It never showed: no reminder (ads-reminder.md, Trigger). */
    FAILED,

    /** Shown and closed before its reward. */
    CLOSED_EARLY,

    /** Watched to its reward. */
    WATCHED,
}

/**
 * A pop-up ad that really played just closed (1.0.9, ads-reminder.md): the gallery may show the "Don't want ads?"
 * sheet once. [closedAt] is `elapsedRealtime`; [reward] the intro's earned fill, shown as the sheet's first line (DR3)
 * or as the usual gallery line when the sheet doesn't show.
 */
data class AdClosed(val closedAt: Long, val reward: Spin?)

/** What the gallery does with an [AdClosed] it took: the sheet or not, and the reward line either way. */
data class ReminderTurn(val sheet: Boolean, val reward: Spin?)

/**
 * The capped interstitial (design doc Ad rules R3-9): checked only after leaving the completion screen of a picture
 * finished just now, never on the play canvas and never before or during Share. Preloaded on that completion screen
 * when the caps would allow it, so leaving shows it at once; a no-fill is skipped silently. From 1.0.7 (ad-spots.md) the
 * rewarded interstitial takes its place when loaded, under the same caps, and a completion bonus watched on that screen
 * blocks both formats on its exit (R2-1). Unity doesn't bid on rewarded interstitials, so today's interstitial is the
 * fallback, keeping fill.
 */
class Interstitials(
    private val monetization: Monetization,
    private val gateway: AdGateway,
    private val encodeState: (CanvasRef) -> EncodeState,
    private val analytics: Analytics = Analytics.None,
    private val bonusWatched: (CanvasRef) -> Boolean = { false },
    private val log: (String) -> Unit = { Log.i(TAG, it) },
    /** Where the ad is shown: AdMob throws off the main thread (1.0.7 crash: the shell plays the intro in the app scope). */
    private val main: CoroutineContext = Dispatchers.Main,
    /** Loads Play's prices for the sheet when a pop-up ad may follow (DR2: decided once, prices must be ready). */
    private val preparePrices: () -> Unit = {},
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private val _adClosed = MutableStateFlow<AdClosed?>(null)

    /** The last pop-up ad that really played and closed, until the gallery takes it ([takeReminder]). */
    val adClosed: StateFlow<AdClosed?> = _adClosed.asStateFlow()

    /** The moment of the intro the shell is showing, for its events (ad-moments E11). */
    private var introMoment = AdMoment.LEAVE_FRESH_COMPLETION

    /** The rules the intro was allowed under: a rollback while it's up cancels its video (E9). */
    private var introRules: AdRules? = null

    private fun context(moment: AdMoment, sharing: Boolean, bonus: Boolean = false, leave: CanvasLeave? = null) =
        InterstitialContext(moment, monetization.entitlements.value, sharing, bonus, leave)

    /** The lights-down completion is on screen: preload only if leaving it now could show an ad. No consent form here. */
    suspend fun onFreshCompletion() {
        if (monetization.interstitialBlock(context(AdMoment.LEAVE_FRESH_COMPLETION, sharing = false)) != null) return
        gateway.start()
        gateway.preloadInterstitial()
        gateway.want(AdSlot.REWARDED_INTERSTITIAL)
        preparePrices()
    }

    /**
     * The gallery is on screen (ad-moments E6): under the new rules, for a player who still sees ads, the pop-up ads
     * load here, so leaving the next canvas can show one at once and nothing downloads during play (#43). An ad held
     * over 55 minutes is dropped and loaded again. Under the classic rules nothing changes: the completion preloads.
     */
    suspend fun onGallery() {
        if (monetization.entitlements.value.adsRemoved || monetization.adRules() != AdRules.NEW) return
        gateway.start()
        gateway.preloadInterstitial()
        gateway.want(AdSlot.REWARDED_INTERSTITIAL)
        preparePrices()
    }

    /**
     * A canvas opened (E6): nothing ad-related loads during play. The rewarded interstitial stops being wanted (an expiry
     * would reload it) and a waiting interstitial load is dropped; ads already loaded stay for the next exit.
     */
    fun onCanvasOpened() {
        gateway.unwant(AdSlot.REWARDED_INTERSTITIAL)
        gateway.dropPendingInterstitial()
    }

    /** Back on the gallery from that completion screen. */
    suspend fun onLeftFreshCompletion(activity: Activity, ref: CanvasRef, canShow: () -> Boolean = { true }): ReturnAd {
        // A loaded one stays; under the new rules the gallery wants it again for the next leave (E6).
        gateway.unwant(AdSlot.REWARDED_INTERSTITIAL)
        val rules = monetization.adRules()
        val ctx = context(AdMoment.LEAVE_FRESH_COMPLETION, sharing(ref), bonusWatched(ref))
        return check(activity, ctx, rules, canShow)
    }

    /**
     * Back from an unfinished canvas onto the gallery (ad-moments F2, eng E4): the rewarded interstitial's intro when
     * the new rules allow it (half done, a gem placed this visit) and it's loaded. Never a plain interstitial on Back
     * (review D1: AdMob's rules on interstitials after back navigation), so `not_loaded` when the intro isn't ready.
     */
    suspend fun onLeftCanvas(activity: Activity, ref: CanvasRef, leave: CanvasLeave, canShow: () -> Boolean = { true }): ReturnAd {
        val rules = monetization.adRules()
        return check(activity, context(AdMoment.LEAVE_CANVAS, sharing(ref), leave = leave), rules, canShow)
    }

    /** Back from a canvas, wherever it lands (E5): `canvas_left` with the progress bucket. */
    fun canvasLeft(ref: CanvasRef, leave: CanvasLeave) {
        leave.bucket?.let { analytics.log(AnalyticsEvent.canvasLeft(ref, leave.width, leave.height, it)) }
    }

    /** Still encoding, or a video or picture waiting for the share sheet: the ad would land during Share. */
    private fun sharing(ref: CanvasRef): Boolean = when (encodeState(ref)) {
        is EncodeState.Running, is EncodeState.Video, is EncodeState.Picture -> true
        else -> false
    }

    private suspend fun check(activity: Activity, ctx: InterstitialContext, rules: AdRules, canShow: () -> Boolean): ReturnAd {
        val block = monetization.interstitialBlock(ctx)
        if (block != null) {
            log("interstitial blocked: $block")
            // Not a pop-up ad moment at all (a finished or untouched canvas, any leave under the classic rules): no event.
            if (block != AdBlock.WRONG_MOMENT) blocked(ctx.moment, block.name.lowercase(), rules)
            return ReturnAd.NONE
        }
        // The last moment (E9): a purchase, restore or another screen since the check cancels it.
        if (!stillAllowed(rules, canShow)) {
            log("interstitial cancelled at the last moment")
            blocked(ctx.moment, CANCELLED, rules)
            return ReturnAd.NONE
        }
        if (AdSlot.REWARDED_INTERSTITIAL in gateway.slotsReady.value) {
            introMoment = ctx.moment
            introRules = rules
            return ReturnAd.INTRO
        }
        // Leaving a canvas shows only the opt-in intro, never a plain interstitial on Back (founder, review D1).
        if (ctx.moment == AdMoment.LEAVE_CANVAS) {
            blocked(ctx.moment, NOT_LOADED, rules)
            return ReturnAd.NONE
        }
        val shown = gateway.showInterstitial(
            activity,
            onShown = {
                monetization.onInterstitialShown()
                analytics.log(AnalyticsEvent.interstitialShown(ctx.moment, rules))
            },
            onClosed = { played -> if (played) _adClosed.value = AdClosed(now(), reward = null) },
        )
        log(if (shown) "interstitial shown" else "interstitial allowed, none loaded")
        if (!shown) blocked(ctx.moment, NOT_LOADED, rules)
        return if (shown) ReturnAd.INTERSTITIAL else ReturnAd.NONE
    }

    /** [canShow] is the shell's: its Activity is resumed and the gallery is on top. */
    private suspend fun stillAllowed(rules: AdRules, canShow: () -> Boolean): Boolean =
        !monetization.entitlements.value.adsRemoved && monetization.adRules() == rules && canShow() && gateway.adsAllowed()

    private fun blocked(moment: AdMoment, rule: String, rules: AdRules) =
        analytics.log(AnalyticsEvent.interstitialBlocked(moment, rule, rules))

    /**
     * A pop-up ad moment passed because another interruption took the return (F4): [rule] is `reminder_ask`,
     * `review` or `collection_reward`.
     */
    suspend fun skippedFor(ref: CanvasRef, moment: AdMoment, rule: String) {
        // Only an ad the rules would have allowed was lost (a bonus watched isn't read here: reading it releases it).
        if (monetization.interstitialBlock(context(moment, sharing(ref))) != null) return
        blocked(moment, rule, monetization.adRules())
    }

    /** Left a fresh completion with no interstitial check (another interruption took the return): release its state. */
    fun leftWithoutAd(ref: CanvasRef) {
        gateway.unwant(AdSlot.REWARDED_INTERSTITIAL)
        bonusWatched(ref)
    }

    /**
     * The intro is on screen. Classic rules: it counts toward the gap and the daily cap whether skipped or watched. New
     * rules (C3, eng E7): a skip is that exit's ad only; the gap starts when its video really shows ([playIntro]).
     */
    suspend fun introShown() {
        val rules = monetization.adRules()
        if (rules == AdRules.CLASSIC) monetization.onInterstitialShown()
        analytics.log(AnalyticsEvent.rewardedIntroShown(introMoment, rules))
    }

    /**
     * Watch now, or the countdown ran out: the video plays now, its reward 1 fill (DR-D17), granted here (the app scope).
     * A shown video starts the rewarded quiet. One that played (closed early or watched) raises [adClosed], with the
     * reward when earned, for the gallery's reminder turn (1.0.9); one that never showed is [IntroOutcome.FAILED].
     */
    suspend fun playIntro(activity: Activity, canShow: () -> Boolean = { true }): IntroOutcome {
        val rules = monetization.adRules()
        val moment = introMoment
        analytics.log(AnalyticsEvent.rewardedIntroStarted(moment, rules))
        // The last moment (E9): a purchase or restore while the intro was up cancels the video.
        if (monetization.entitlements.value.adsRemoved || !canShow() || !gateway.adsAllowed() || introRules?.let { it != rules } == true) {
            return IntroOutcome.FAILED
        }
        val done = CompletableDeferred<Boolean>()
        var earned = false
        val shown = withContext(main) {
            gateway.showSlot(activity, AdSlot.REWARDED_INTERSTITIAL, onEarned = { earned = true }) { shown ->
                if (shown) {
                    monetization.onRewardedShown()
                    if (rules == AdRules.NEW) monetization.onInterstitialShown()
                }
                done.complete(shown)
            }
        }
        if (!shown || !done.await()) return IntroOutcome.FAILED
        if (!earned) {
            _adClosed.value = AdClosed(now(), reward = null)
            return IntroOutcome.CLOSED_EARLY
        }
        monetization.earnBonusFills()
        analytics.log(AnalyticsEvent.rewardedIntroWatched(moment, rules))
        val reward = SpotRules.BONUS_FILLS
        analytics.log(AnalyticsEvent.inventoryEarned(reward.item, EarnSource.VIDEO, reward.amount))
        _adClosed.value = AdClosed(now(), reward)
        return IntroOutcome.WATCHED
    }

    /**
     * The gallery is up after a pop-up ad (1.0.9, design DR2): decided once, here. The sheet shows when the close is
     * fresh (within [REMINDER_FRESH_MS]: a flag left while the app was away never shows hours later, eng O1), the
     * player is Free, the shell says the prices are ready ([pricesReady]) and today's sheet hasn't shown. A shown
     * sheet marks the day; one that isn't shown keeps it. The reward line comes back either way.
     */
    suspend fun takeReminder(pricesReady: Boolean, free: Boolean): ReminderTurn? {
        val closed = _adClosed.value ?: return null
        val fresh = now() - closed.closedAt <= REMINDER_FRESH_MS
        val id = SpotRules.adsReminderId(monetization.today())
        val shownToday = id in monetization.inventory.value.rewarded
        val sheet = fresh && free && pricesReady && !shownToday && monetization.markOnce(id)
        // Cleared only once the mark is saved: clearing first re-keys the gallery's effect mid-save (review).
        _adClosed.value = null
        return ReminderTurn(sheet, closed.reward)
    }

    companion object {
        private const val TAG = "GemmoryAds"

        /** `interstitial_blocked`'s rule when the rules allowed an ad but none was loaded (no fill, or never loaded). */
        private const val NOT_LOADED = "not_loaded"

        /** `interstitial_blocked`'s rule when the last-moment check (E9) cancelled an allowed ad. */
        private const val CANCELLED = "cancelled"

        /** How long after its close a pop-up ad still raises the reminder (eng O1). */
        const val REMINDER_FRESH_MS = 10_000L
    }
}

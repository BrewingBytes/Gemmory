package com.brewingbytes.gemmory.ads

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import com.brewingbytes.gemmory.policy.AdMoment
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

    private fun context(sharing: Boolean, bonus: Boolean = false) =
        InterstitialContext(AdMoment.LEAVE_FRESH_COMPLETION, monetization.entitlements.value, sharing, bonus)

    /** The lights-down completion is on screen: preload only if leaving it now could show an ad. No consent form here. */
    suspend fun onFreshCompletion() {
        if (monetization.interstitialBlock(context(sharing = false)) != null) return
        gateway.start()
        gateway.preloadInterstitial()
        gateway.want(AdSlot.REWARDED_INTERSTITIAL)
        preparePrices()
    }

    /** Back on the gallery from that completion screen. */
    suspend fun onLeftFreshCompletion(activity: Activity, ref: CanvasRef): ReturnAd {
        gateway.unwant(AdSlot.REWARDED_INTERSTITIAL)
        // Still encoding, or a video or picture waiting for the share sheet: the ad would land during Share.
        val sharing = when (encodeState(ref)) {
            is EncodeState.Running, is EncodeState.Video, is EncodeState.Picture -> true
            else -> false
        }
        val block = monetization.interstitialBlock(context(sharing, bonusWatched(ref)))
        if (block != null) {
            log("interstitial blocked: $block")
            return ReturnAd.NONE
        }
        if (AdSlot.REWARDED_INTERSTITIAL in gateway.slotsReady.value) return ReturnAd.INTRO
        val shown = gateway.showInterstitial(
            activity,
            onShown = {
                monetization.onInterstitialShown()
                analytics.log(AnalyticsEvent.interstitialShown)
            },
            onClosed = { played -> if (played) _adClosed.value = AdClosed(now(), reward = null) },
        )
        log(if (shown) "interstitial shown" else "interstitial allowed, none loaded")
        return if (shown) ReturnAd.INTERSTITIAL else ReturnAd.NONE
    }

    /** Left a fresh completion with no interstitial check (another interruption took the return): release its state. */
    fun leftWithoutAd(ref: CanvasRef) {
        gateway.unwant(AdSlot.REWARDED_INTERSTITIAL)
        bonusWatched(ref)
    }

    /** The intro is on screen: it counts toward the gap and the daily cap whether skipped or watched. */
    fun introShown() {
        monetization.onInterstitialShown()
        analytics.log(AnalyticsEvent.rewardedIntroShown)
    }

    /**
     * Watch now, or the countdown ran out: the video plays now, its reward 1 fill (DR-D17), granted here (the app scope).
     * A shown video starts the rewarded quiet. One that played (closed early or watched) raises [adClosed], with the
     * reward when earned, for the gallery's reminder turn (1.0.9); one that never showed is [IntroOutcome.FAILED].
     */
    suspend fun playIntro(activity: Activity): IntroOutcome {
        analytics.log(AnalyticsEvent.rewardedIntroStarted)
        val done = CompletableDeferred<Boolean>()
        var earned = false
        val shown = withContext(main) {
            gateway.showSlot(activity, AdSlot.REWARDED_INTERSTITIAL, onEarned = { earned = true }) { shown ->
                if (shown) monetization.onRewardedShown()
                done.complete(shown)
            }
        }
        if (!shown || !done.await()) return IntroOutcome.FAILED
        if (!earned) {
            _adClosed.value = AdClosed(now(), reward = null)
            return IntroOutcome.CLOSED_EARLY
        }
        monetization.earnBonusFills()
        analytics.log(AnalyticsEvent.rewardedIntroWatched)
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

        /** How long after its close a pop-up ad still raises the reminder (eng O1). */
        const val REMINDER_FRESH_MS = 10_000L
    }
}

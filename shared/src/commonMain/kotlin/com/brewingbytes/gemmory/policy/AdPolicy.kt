package com.brewingbytes.gemmory.policy

import com.brewingbytes.gemmory.save.ByteReader
import com.brewingbytes.gemmory.save.ByteWriter
import com.brewingbytes.gemmory.save.Decoded
import com.brewingbytes.gemmory.save.Envelope
import com.brewingbytes.gemmory.save.MalformedException
import com.brewingbytes.gemmory.save.Refusal
import com.brewingbytes.gemmory.save.i64

/** Where the app is when it asks whether an interstitial may show. */
enum class AdMoment {
    /** Done or back on the completion screen reached by finishing the picture just now. The only allowed moment. */
    LEAVE_FRESH_COMPLETION,

    /** Leaving a completion still (a finished tile reopened from the gallery). Founder call for #7: never. */
    LEAVE_COMPLETION_STILL,

    PLAY_CANVAS,
    SHARE,

    /** Back from an unfinished canvas onto the gallery (ad-moments F2): a break, never during play. New rules only. */
    LEAVE_CANVAS,

    /**
     * The "Halfway there" break card's Continue (1.1.2, ad-placements.md): the gem that took a sheet to 50% (or 75%,
     * when 50% showed nothing) opens a card first, so the ad never lands on a tap. New rules only.
     */
    HALFWAY,

    /** Opening a canvas the player already started, from its gallery tile, the first such open of a session (1.1.2). */
    OPEN_STARTED_CANVAS,
}

/**
 * Which interstitial rules apply (ad-moments C1, eng E1/E8). [NEW] is the default; [CLASSIC] is the rule set before
 * ad-moments, chosen by the signed catalog's `"adRules": "classic"` to roll back without a release.
 */
enum class AdRules { NEW, CLASSIC }

/**
 * The 1.1.2 ad placements (docs/designs/ad-placements.md), each of which the signed catalog's `"adsOff"` list can turn
 * off without a release. [param] is the catalog value and the analytics `placement`. `adRules: classic` turns them all
 * off too.
 */
enum class AdPlacement(val param: String) {
    /** The interstitial after the "Halfway there" card at 50% of a sheet (retried at 75%). */
    HALFWAY("halfway"),

    /** The interstitial before a canvas the player already started, the first such open of a session. */
    CANVAS_OPEN("canvas_open"),

    /** The adaptive banner at the bottom of the gallery. */
    BANNER("banner"),
    ;

    companion object {
        fun of(param: String): AdPlacement? = entries.firstOrNull { it.param == param }
    }
}

/**
 * What the canvas knew when the player left it with Back (eng E4): [placed] of [total] gems, [placedThisVisit] since it
 * opened. Read before the session closes, so the shell never reads a closed canvas.
 */
data class CanvasLeave(val placed: Int, val total: Int, val placedThisVisit: Int, val width: Int = 0, val height: Int = 0) {
    /** Some gems placed, not all: a finished canvas belongs to the completion screen. */
    val unfinished: Boolean get() = placed in 1 until total

    /** At least half placed (ad-moments F2). */
    val halfDone: Boolean get() = total > 0 && placed * 2 >= total

    /** `canvas_left`'s bucket (eng E5): 0, 1_24, 25_49, 50_74, 75_99. Null for a finished canvas. */
    val bucket: String?
        get() {
            if (total <= 0 || placed >= total) return null
            if (placed <= 0) return "0"
            val percent = placed.toLong() * 100 / total
            return when {
                percent < 25 -> "1_24"
                percent < 50 -> "25_49"
                percent < 75 -> "50_74"
                else -> "75_99"
            }
        }
}

/** Why an interstitial may not show. Each rule set checks in its own order: see `newBlock` and `classicBlock`. */
enum class AdBlock {
    WRONG_MOMENT,
    ADS_REMOVED,
    SHARING,

    /** A completion bonus video was watched on this completion screen, however long ago (ad-spots R2-1, DR-D15). */
    BONUS_WATCHED,
    FIRST_SESSION,
    BEFORE_SECOND_FINISH,
    DAILY_CAP,
    TOO_SOON,
    AFTER_REWARDED,

    /** Leaving a canvas with no gem placed since it opened (ad-moments C5 guard, eng E3). */
    NO_GEM,

    /** Leaving a canvas under half done (ad-moments F2). */
    BELOW_HALF,
}

/**
 * [sharing]: an encode or the share flow is still running for the picture, so the ad would land during share.
 * [bonusWatched]: the completion bonus (1.0.7) was watched on the completion screen being left.
 * [leave]: for [AdMoment.LEAVE_CANVAS], what the canvas knew when it was left.
 */
data class InterstitialContext(
    val moment: AdMoment,
    val entitlements: Entitlements,
    val sharing: Boolean = false,
    val bonusWatched: Boolean = false,
    val leave: CanvasLeave? = null,
)

/**
 * Persisted ad-cap state. [launchedBefore] tells a later cold start from the first; [finishes] counts pictures
 * finished on this install. Times are wall-clock millis.
 */
data class AdPolicyState(
    val launchedBefore: Boolean = false,
    val firstSessionOver: Boolean = false,
    val finishes: Int = 0,
    val lastInterstitialAt: Long? = null,
    val lastRewardedAt: Long? = null,
    val interstitialDay: Long = 0,
    val interstitialsToday: Int = 0,
)

/**
 * The interstitial rules. [AdRules.NEW] (ad-moments C5): when leaving the completion screen of a picture just finished,
 * or Back from a canvas at least half done with a gem placed on that visit; never before or during share; at least
 * 3 min apart; never within 2 min of a rewarded ad; never for VIP or remove-ads.
 *
 * [AdRules.CLASSIC] (design doc, Ad rules R3-9; CEO D6; eng E5, D6), the rollback: only when leaving a fresh
 * completion; never in the first session, which ends on the first foreground after ≥ 30 min in the background or on a
 * later cold start; never before the 2nd finished picture; at least 10 min apart and at most 4 a local day; never
 * within 2 min of a rewarded ad; never for VIP or remove-ads.
 *
 * Both rule sets keep the same state current (eng E2), so a switch either way applies at once. Not thread-safe: one
 * caller at a time.
 */
class AdPolicy(
    private val clock: DayClock,
    private val store: StateStore<AdPolicyState>,
    private val rules: () -> AdRules = { AdRules.NEW },
) {
    private var state: AdPolicyState = store.load() ?: AdPolicyState()

    /** In memory only: a process killed in the background comes back as a cold start, which ends the session anyway. */
    private var backgroundSince: Long? = null

    private fun commit(next: AdPolicyState) {
        if (next == state) return
        state = next
        store.save(next)
    }

    /** Pictures finished on this install, counting the one just finished (the completion bonus waits for 2, DR-D3). */
    val finishes: Int get() = state.finishes

    /** The first session is over (D6): from now on the gallery offers its quiet "VIP" action (design D3). */
    val firstSessionOver: Boolean get() = state.firstSessionOver

    /** Once per process. A cold start after the first one ends the first session (D6). */
    fun onProcessStart() {
        commit(if (state.launchedBefore) state.copy(firstSessionOver = true) else state.copy(launchedBefore = true))
    }

    fun onBackground() {
        backgroundSince = clock.nowMillis()
    }

    fun onForeground() {
        val since = backgroundSince ?: return
        backgroundSince = null
        if (clock.nowMillis() - since >= FIRST_SESSION_BACKGROUND_MS) commit(state.copy(firstSessionOver = true))
    }

    fun onPictureFinished() {
        commit(state.copy(finishes = state.finishes + 1))
    }

    /** A rewarded ad closed (watched or not): no interstitial for the next 2 min. */
    fun onRewardedShown() {
        commit(state.copy(lastRewardedAt = clock.nowMillis()))
    }

    /**
     * An interstitial or a rewarded interstitial's intro showed (ad-spots: the intro counts toward the gap and the daily
     * cap whether it's skipped or watched; a watched video also calls [onRewardedShown]).
     */
    fun onInterstitialShown() {
        val today = clock.today()
        val count = if (state.interstitialDay == today) state.interstitialsToday else 0
        commit(state.copy(lastInterstitialAt = clock.nowMillis(), interstitialDay = today, interstitialsToday = count + 1))
    }

    /** Null when an interstitial may show now, else the first rule that blocks it. */
    fun blockFor(ctx: InterstitialContext): AdBlock? {
        normalizeMovedClock()
        return if (rules() == AdRules.NEW) newBlock(ctx) else classicBlock(ctx)
    }

    private fun newBlock(ctx: InterstitialContext): AdBlock? {
        val now = clock.nowMillis()
        val s = state
        // A canvas leave without its CanvasLeave can't be judged: treated as the wrong moment.
        val leave = ctx.leave.takeIf { ctx.moment == AdMoment.LEAVE_CANVAS }
        return when {
            ctx.moment !in NEW_MOMENTS -> AdBlock.WRONG_MOMENT
            ctx.entitlements.adsRemoved -> AdBlock.ADS_REMOVED
            ctx.sharing -> AdBlock.SHARING
            ctx.bonusWatched -> AdBlock.BONUS_WATCHED
            // The 1.1.2 placements wait for a second session, like the classic rules' first ad (ad-placements.md).
            ctx.moment in PLACEMENT_MOMENTS && !s.firstSessionOver -> AdBlock.FIRST_SESSION
            ctx.moment == AdMoment.LEAVE_CANVAS && (leave == null || !leave.unfinished) -> AdBlock.WRONG_MOMENT
            leave != null && leave.placedThisVisit <= 0 -> AdBlock.NO_GEM
            leave != null && !leave.halfDone -> AdBlock.BELOW_HALF
            s.lastInterstitialAt != null && now - s.lastInterstitialAt < NEW_MIN_GAP_MS -> AdBlock.TOO_SOON
            s.lastRewardedAt != null && now - s.lastRewardedAt < REWARDED_QUIET_MS -> AdBlock.AFTER_REWARDED
            else -> null
        }
    }

    private fun classicBlock(ctx: InterstitialContext): AdBlock? {
        val now = clock.nowMillis()
        val s = state
        return when {
            ctx.moment != AdMoment.LEAVE_FRESH_COMPLETION -> AdBlock.WRONG_MOMENT
            ctx.entitlements.adsRemoved -> AdBlock.ADS_REMOVED
            ctx.sharing -> AdBlock.SHARING
            ctx.bonusWatched -> AdBlock.BONUS_WATCHED
            !s.firstSessionOver -> AdBlock.FIRST_SESSION
            s.finishes < MIN_FINISHES -> AdBlock.BEFORE_SECOND_FINISH
            s.interstitialDay == clock.today() && s.interstitialsToday >= MAX_PER_DAY -> AdBlock.DAILY_CAP
            s.lastInterstitialAt != null && now - s.lastInterstitialAt < MIN_GAP_MS -> AdBlock.TOO_SOON
            s.lastRewardedAt != null && now - s.lastRewardedAt < REWARDED_QUIET_MS -> AdBlock.AFTER_REWARDED
            else -> null
        }
    }

    fun canShowInterstitial(ctx: InterstitialContext): Boolean = blockFor(ctx) == null

    /**
     * A clock moved back leaves times in the future, which would block for as long as it was moved. They are pulled
     * back to now, so the gap rules count again from this moment (conservative, and bounded).
     */
    private fun normalizeMovedClock() {
        val now = clock.nowMillis()
        val s = state
        commit(
            s.copy(
                lastInterstitialAt = s.lastInterstitialAt?.coerceAtMost(now),
                lastRewardedAt = s.lastRewardedAt?.coerceAtMost(now),
            ),
        )
    }

    companion object {
        const val FIRST_SESSION_BACKGROUND_MS = 30 * 60_000L
        const val MIN_FINISHES = 2
        const val MIN_GAP_MS = 10 * 60_000L
        const val MAX_PER_DAY = 4
        const val REWARDED_QUIET_MS = 2 * 60_000L

        /** The new rules' gap between two pop-up ads (ad-moments C5, founder D6: AdMob's repeated-interstitial rule). */
        const val NEW_MIN_GAP_MS = 3 * 60_000L

        /** The moments the new rules allow at all. */
        val NEW_MOMENTS = setOf(AdMoment.LEAVE_FRESH_COMPLETION, AdMoment.LEAVE_CANVAS, AdMoment.HALFWAY, AdMoment.OPEN_STARTED_CANVAS)

        /** The 1.1.2 placements' moments (ad-placements.md), each behind the catalog's `adsOff`. */
        val PLACEMENT_MOMENTS = setOf(AdMoment.HALFWAY, AdMoment.OPEN_STARTED_CANVAS)
    }
}

/**
 * The ad-cap file `filesDir/ledger/ads`, "GMRA" v1. Body, big-endian: u8 flags (1 launched before, 2 first session
 * over, 4 has last interstitial, 8 has last rewarded), u32 finishes, i64 last interstitial, i64 last rewarded (0 when
 * absent), i64 interstitial day, u8 interstitials that day.
 */
object AdPolicyCodec {
    val MAGIC = "GMRA".encodeToByteArray()
    const val VERSION = 1

    fun encode(state: AdPolicyState): ByteArray {
        val w = ByteWriter()
        var flags = 0
        if (state.launchedBefore) flags = flags or 1
        if (state.firstSessionOver) flags = flags or 2
        if (state.lastInterstitialAt != null) flags = flags or 4
        if (state.lastRewardedAt != null) flags = flags or 8
        w.u8(flags)
        w.u32(state.finishes)
        w.i64(state.lastInterstitialAt ?: 0)
        w.i64(state.lastRewardedAt ?: 0)
        w.i64(state.interstitialDay)
        w.u8(state.interstitialsToday.coerceAtMost(0xFF))
        return Envelope.wrap(MAGIC, VERSION, w.toByteArray())
    }

    fun decode(bytes: ByteArray): Decoded<AdPolicyState> {
        val opened = when (val o = Envelope.open(bytes, MAGIC)) {
            is Decoded.Refused -> return o
            is Decoded.Ok -> o.value
        }
        if (opened.version > VERSION) return Decoded.Refused(Refusal.NewerVersion(opened.version))
        if (opened.version < VERSION) return Decoded.Refused(Refusal.NoMigration(opened.version))
        val state = try {
            val r = ByteReader(opened.body)
            val flags = r.u8()
            val finishes = r.u32()
            val lastInterstitial = r.i64()
            val lastRewarded = r.i64()
            val day = r.i64()
            val today = r.u8()
            if (r.remaining != 0 || flags > 0xF || finishes < 0) throw MalformedException()
            AdPolicyState(
                launchedBefore = flags and 1 != 0,
                firstSessionOver = flags and 2 != 0,
                finishes = finishes,
                lastInterstitialAt = lastInterstitial.takeIf { flags and 4 != 0 },
                lastRewardedAt = lastRewarded.takeIf { flags and 8 != 0 },
                interstitialDay = day,
                interstitialsToday = today,
            )
        } catch (_: MalformedException) {
            null
        } ?: return Decoded.Refused(Refusal.Malformed)
        return Decoded.Ok(state)
    }
}

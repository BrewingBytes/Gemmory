package com.brewingbytes.gemmory.ads

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.brewingbytes.gemmory.bundled.BundledPicture
import com.brewingbytes.gemmory.policy.AdBlock
import com.brewingbytes.gemmory.policy.AdPolicy
import com.brewingbytes.gemmory.policy.AdPolicyCodec
import com.brewingbytes.gemmory.policy.AdPlacement
import com.brewingbytes.gemmory.policy.AdRules
import com.brewingbytes.gemmory.policy.Allowance
import com.brewingbytes.gemmory.policy.ConsumeResult
import com.brewingbytes.gemmory.policy.Cover
import com.brewingbytes.gemmory.policy.DailyLedger
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.DayKind
import com.brewingbytes.gemmory.policy.DayResult
import com.brewingbytes.gemmory.policy.Entitlements
import com.brewingbytes.gemmory.policy.InterstitialContext
import com.brewingbytes.gemmory.policy.Inventory
import com.brewingbytes.gemmory.policy.InventoryCodec
import com.brewingbytes.gemmory.policy.InventoryState
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.LedgerCodec
import com.brewingbytes.gemmory.policy.RewardType
import com.brewingbytes.gemmory.policy.Spin
import com.brewingbytes.gemmory.policy.SpotRules
import com.brewingbytes.gemmory.storage.AndroidFileStore
import com.brewingbytes.gemmory.storage.FileStateStore
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Locked bundled pictures the player unlocked (design doc, unlock storage): permanent, in shared preferences that
 * may be backed up (no user content).
 */
class PictureUnlocks(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))

    private val _unlocked = MutableStateFlow(prefs.getStringSet(KEY, emptySet()).orEmpty().toSet())
    val unlocked: StateFlow<Set<String>> = _unlocked.asStateFlow()

    fun unlock(pictureId: String) {
        _unlocked.update { it + pictureId }
        prefs.edit { putStringSet(KEY, _unlocked.value) }
    }

    companion object {
        /** Backed up, so unlocks survive a reinstall (#32, BackupRulesTest). */
        internal const val FILE = StorageLayout.Prefs.UNLOCKS
        private const val KEY = "pictures"
    }
}

/**
 * A locked picture shows "Watch to unlock" until it's unlocked, or for VIP. One already started stays open whatever
 * the entitlement (eng E4c: entitlement is checked at Start only, so a lapsed VIP keeps started canvases).
 */
fun isLocked(picture: BundledPicture, unlocked: Set<String>, entitlements: Entitlements, started: Boolean, adsOn: Boolean = true): Boolean =
    isLocked(picture.locked, picture.id, unlocked, entitlements, started, adsOn)

/**
 * App-scoped home of the pure policies (eng E5): [DailyLedger] and [AdPolicy] under `filesDir/ledger` (never backed up,
 * BackupRulesTest), the permanent picture unlocks, and [entitlements] from billing (#8), which the allowance follows.
 * The policies aren't thread-safe, so every call runs on [policy], one at a time.
 */
class Monetization(
    filesDir: File,
    clock: DayClock,
    val unlocks: PictureUnlocks,
    private val scope: CoroutineScope,
    private val policy: CoroutineDispatcher,
    reporter: NonFatalReporter = NonFatalReporter.Logcat,
    override val entitlements: StateFlow<Entitlements> = MutableStateFlow(Entitlements.FREE),
    /**
     * Counts this process as a cold start now. The app passes false and calls [onProcessStart] at the process's first
     * foreground instead (T35, eng D11), so a reminder or reboot starting it in the background never ends the first
     * session. False also for a test's second instance in the same process.
     */
    processStart: Boolean = true,
    /** Rewards come from videos; false while ads are off (#203), when what a video gives is free. */
    override val adsOn: Boolean = true,
    /**
     * The interstitial rules (ad-moments C1, eng E8): the signed catalog's `adRules`, read on the policy thread at each
     * check, so a rollback applies from the next check after the catalog arrives.
     */
    private val rules: () -> AdRules = { AdRules.NEW },
    /** Picks a wheel's prize (0 until 100): random, fixed in tests. */
    private val roll: () -> Int = { Random.nextInt(100) },
    /** The 1.1.2 placements the signed catalog's `adsOff` turned off (ad-placements.md). */
    private val placementsOff: () -> Set<AdPlacement> = { emptySet() },
) : PlayerAccess {
    override val unlocked: StateFlow<Set<String>> get() = unlocks.unlocked
    /** The inventory (#38), backed up unlike the ledger; the ledger keeps its photo canvases in it. */
    private val items by lazy {
        Inventory(FileStateStore(AndroidFileStore(filesDir), StorageLayout.INVENTORY, InventoryCodec::encode, InventoryCodec::decode, reporter::report), roll)
    }
    private val ledger by lazy {
        DailyLedger(
            clock,
            FileStateStore(AndroidFileStore(filesDir), StorageLayout.LEDGER_DAILY, LedgerCodec::encode, LedgerCodec::decode, reporter::report),
            bank = items,
        )
    }
    private val ads by lazy {
        AdPolicy(clock, FileStateStore(AndroidFileStore(filesDir), StorageLayout.LEDGER_ADS, AdPolicyCodec::encode, AdPolicyCodec::decode, reporter::report), rules)
    }

    private val _allowance = MutableStateFlow<Allowance>(Allowance.Free)

    /** Drives the Preview allowance line and the gallery note (design D5). */
    override val allowance: StateFlow<Allowance> = _allowance.asStateFlow()

    private val _inventory = MutableStateFlow(InventoryState())

    /** What the inventory holds (#38): the gallery's Inventory sheet, the tool well's count and the kept canvases. */
    override val inventory: StateFlow<InventoryState> = _inventory.asStateFlow()

    private val _finishes = MutableStateFlow(0)

    /** Pictures finished on this install (the completion bonus waits for the 2nd, DR-D3; Today's gift for the 1st). */
    val finishes: StateFlow<Int> = _finishes.asStateFlow()

    private val today: () -> Long = clock::today

    private val _firstSessionOver = MutableStateFlow(false)

    /** From the 2nd session on, the gallery offers its quiet "VIP" action (design D3; the session is eng D6's). */
    val firstSessionOver: StateFlow<Boolean> = _firstSessionOver.asStateFlow()

    private var midnight: Job? = null

    private val following: Job

    init {
        scope.launch(policy) {
            if (processStart) ads.onProcessStart()
            _firstSessionOver.value = ads.firstSessionOver
            _finishes.value = ads.finishes
        }
        armMidnight()
        // VIP starting or lapsing changes the allowance at once (Unlimited, or back to today's free canvas).
        following = scope.launch { entitlements.collect { withContext(policy) { refreshLocked() } } }
    }

    /** The process came to the screen for the first time (eng D11): a cold start after the first one ends the first session. */
    fun onProcessStart() {
        scope.launch(policy) {
            ads.onProcessStart()
            _firstSessionOver.value = ads.firstSessionOver
        }
    }

    /** Stops the midnight refresh and the entitlement follower, for a test that replaces this instance. */
    @Synchronized
    fun close() {
        midnight?.cancel()
        following.cancel()
    }

    /**
     * Refreshes at every local midnight while the process lives. Re-armed on each foreground, so a clock or time zone
     * moved while the app was away can't leave it waiting for the wrong midnight.
     */
    @Synchronized
    private fun armMidnight() {
        midnight?.cancel()
        midnight = scope.launch {
            while (true) {
                val wait = withContext(policy) {
                    refreshLocked()
                    ledger.millisUntilReset()
                }
                delay(wait + MIDNIGHT_SLACK_MS)
            }
        }
    }

    private fun refreshLocked() {
        _allowance.value = ledger.allowance(entitlements.value)
        _inventory.value = items.state
        // Never below the optimistic bump onPictureFinished made before its ledger write lands (review).
        _finishes.value = maxOf(ads.finishes, _finishes.value)
    }

    /** Today, local epoch days (Today's gift is once a day). */
    fun today(): Long = today.invoke()

    /** The completion bonus: a surprise gift (1.1.2, [BonusPrize]; 1 fill before), once for [earnId] (SpotRules.bonusId). */
    suspend fun earnBonusOnce(earnId: String): Spin? = onPolicy { items.openBonus(earnId) }

    /** The rewarded interstitial's reward (DR-D17): 1 fill. */
    suspend fun earnBonusGift(): Spin = onPolicy { items.bonusGift() }

    /** Today's gift after its video (DR-D11): null when [earnId] already paid, or for VIP. */
    suspend fun openGift(earnId: String): Spin? = onPolicy { if (entitlements.value.vip) null else items.openGift(earnId) }

    /** "Same again" after a 5-day spin (DR-D12), once per spin: null when already paid, or for VIP. */
    suspend fun sameAgain(spin: Spin): Spin? = onPolicy {
        if (entitlements.value.vip) null else items.sameAgain(spin, SpotRules.againId(items.state.spinsUsed))
    }

    /** Records [id] once (Today's popup shown on a day, DR-D5). */
    suspend fun markOnce(id: String): Boolean = onPolicy { items.markOnce(id) }

    private suspend fun <T> onPolicy(block: () -> T): T = withContext(policy) {
        block().also { refreshLocked() }
    }

    suspend fun refresh() = onPolicy { }

    /** Start on Preview (eng E4a): idempotent per draft. */
    override suspend fun consume(draftId: String): ConsumeResult = onPolicy { ledger.consume(draftId, entitlements.value) }

    /** The canvas couldn't be written: give the allowance back. */
    override suspend fun release(draftId: String) {
        onPolicy { ledger.release(draftId) }
    }

    /** An extra-canvas video was watched to the end, or the canvas came free while ads are off (#203). */
    suspend fun grantReward() = onPolicy { ledger.grantReward() }

    suspend fun graceAvailable(type: RewardType): Boolean = onPolicy { ledger.graceAvailable(type) }

    suspend fun useGrace(type: RewardType): Boolean = onPolicy { ledger.useGrace(type) }

    /** Fills from a rewarded video, today's fills grace (#38), or free while ads are off (#203). */
    suspend fun earnFills() = onPolicy { items.earn(Item.FILLS, Inventory.FILLS_PER_VIDEO) }

    /** A completed collection's unlock token (T37, CEO C6), once per [earnId]; true when it was added now. */
    suspend fun earnTokenOnce(earnId: String): Boolean = onPolicy { items.earnOnce(Item.UNLOCK_TOKEN, 1, earnId) }

    /** T56's reward: one photo canvas once for [earnId]; never for VIP, who has no inventory. True when it was added now. */
    suspend fun earnCanvasOnce(earnId: String): Boolean = onPolicy {
        !entitlements.value.vip && items.earnOnce(Item.PHOTO_CANVAS, 1, earnId)
    }

    /** Spends one [item] for [useId] (idempotent per use); false when none is left. VIP spends nothing. */
    override suspend fun spend(item: Item, useId: String): Boolean = onPolicy {
        entitlements.value.vip || items.spend(item, useId)
    }

    /** Opens [pictureId] for good with an unlock token (#38); false when there is none. */
    suspend fun useToken(pictureId: String): Boolean {
        if (!spend(Item.UNLOCK_TOKEN, "unlock-$pictureId")) return false
        unlocks.unlock(pictureId)
        return true
    }

    /** The 5-day streak gift's spin (#38): the prize is added at once. Null when none is waiting, and for VIP. */
    suspend fun spin(): Spin? = onPolicy { if (entitlements.value.vip) null else items.spin() }

    /** Streak freezes held (#102), read on the policy thread; 0 for VIP, which never spends them (O2). */
    suspend fun freezes(): Int = onPolicy { if (entitlements.value.vip) 0 else items.count(Item.STREAK_FREEZE) }

    /**
     * A picture was finished (#101, O2): [day] resolves the streak with VIP and the streak freezes held and saves it
     * (committed, O3); only then, for a new streak day, is each freeze it used spent, once per covered day (#102, E5:
     * a crash in between keeps the freeze, never loses the day), and every 5th day earns a spin for players without VIP
     * (#33). VIP never spends a held freeze: those are kept for after a lapse.
     */
    suspend fun streakDay(day: (vip: Boolean, freezes: Int) -> DayResult?): DayResult? = onPolicy {
        val vip = entitlements.value.vip
        day(vip, if (vip) 0 else items.count(Item.STREAK_FREEZE))?.also { result ->
            if (vip) return@also
            for (covered in result.covered) {
                if (covered.kind == DayKind.FREEZE) items.spend(Item.STREAK_FREEZE, "freeze-${covered.day}")
            }
            items.onStreakDay(result.length)
        }
    }

    /**
     * A streak repair (#102): [repair] runs on the policy thread with what covers a missed day now (VIP; else the
     * streak freezes held), so it reads the same cover as the streak screen offered. It spends nothing.
     */
    suspend fun repairStreak(repair: (Cover) -> DayResult?): DayResult? = onPolicy {
        val vip = entitlements.value.vip
        repair(Cover(vip, if (vip) 0 else items.count(Item.STREAK_FREEZE)))
    }

    suspend fun interstitialBlock(ctx: InterstitialContext): AdBlock? = onPolicy { ads.blockFor(ctx) }

    /** The interstitial rules in force now (ad-moments), read on the policy thread. */
    suspend fun adRules(): AdRules = onPolicy { rules() }

    /**
     * A 1.1.2 placement may run (ad-placements.md): ads on, not VIP or Remove ads, the new rules, and not in the
     * catalog's `adsOff`. The moment's own rules are [interstitialBlock]'s.
     */
    suspend fun placementOn(placement: AdPlacement): Boolean = onPolicy {
        adsOn && !entitlements.value.adsRemoved && rules() == AdRules.NEW && placement !in placementsOff()
    }

    /** Main thread (process lifecycle). */
    fun onForeground() {
        scope.launch(policy) {
            ads.onForeground()
            _firstSessionOver.value = ads.firstSessionOver
        }
        armMidnight()
    }

    fun onBackground() {
        scope.launch(policy) { ads.onBackground() }
    }

    fun onPictureFinished() {
        // Counted at once: the completion screen lays out the bonus's slot on its first frame (DR-D4), before the
        // ledger's write below lands.
        _finishes.value = _finishes.value + 1
        scope.launch(policy) {
            ads.onPictureFinished()
            _finishes.value = ads.finishes
        }
    }

    fun onRewardedShown() {
        scope.launch(policy) { ads.onRewardedShown() }
    }

    fun onInterstitialShown() {
        scope.launch(policy) { ads.onInterstitialShown() }
    }

    private companion object {
        /** Wakes just after midnight, so the new day is certainly "today". */
        const val MIDNIGHT_SLACK_MS = 1_000L
    }
}

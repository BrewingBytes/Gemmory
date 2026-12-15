package com.brewingbytes.gemmory.ads

import com.brewingbytes.gemmory.policy.Allowance
import com.brewingbytes.gemmory.policy.ConsumeResult
import com.brewingbytes.gemmory.policy.DailyLedger
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.Entitlements
import com.brewingbytes.gemmory.policy.Inventory
import com.brewingbytes.gemmory.policy.InventoryCodec
import com.brewingbytes.gemmory.policy.InventoryState
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.LedgerCodec
import com.brewingbytes.gemmory.storage.FileStateStore
import com.brewingbytes.gemmory.storage.FileStore
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * [PlayerAccess] for a shell with no ads and no billing yet (iOS until Stage 3, T66): Android's ads-off mode (#203).
 * Nothing is locked and VIP is never on. The photo canvas allowance is the same [DailyLedger] in the same file
 * ([StorageLayout.LEDGER_DAILY], never backed up), and the inventory is the same [Inventory] file. What a video would
 * give is free, as Android's `Rewarded.free` gives it: [grantCanvas] past today's free canvas, [earnFills] for fills.
 *
 * The policies aren't thread-safe, so every call runs on [policy], one at a time, like Android's `Monetization`.
 */
class AdsOffAccess(
    files: FileStore,
    clock: DayClock,
    scope: CoroutineScope,
    reporter: NonFatalReporter,
    private val policy: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(1),
) : PlayerAccess {
    private val items by lazy {
        Inventory(FileStateStore(files, StorageLayout.INVENTORY, InventoryCodec::encode, InventoryCodec::decode, reporter::report))
    }
    private val ledger by lazy {
        DailyLedger(clock, FileStateStore(files, StorageLayout.LEDGER_DAILY, LedgerCodec::encode, LedgerCodec::decode, reporter::report), bank = items)
    }

    override val entitlements: StateFlow<Entitlements> = MutableStateFlow(Entitlements.FREE)

    override val unlocked: StateFlow<Set<String>> = MutableStateFlow(emptySet())

    override val adsOn: Boolean = false

    private val _allowance = MutableStateFlow<Allowance>(Allowance.Free)
    override val allowance: StateFlow<Allowance> = _allowance.asStateFlow()

    private val _inventory = MutableStateFlow(InventoryState())
    override val inventory: StateFlow<InventoryState> = _inventory.asStateFlow()

    init {
        // Read on the policy thread, then again at every local midnight while the process lives (Android's armMidnight).
        scope.launch {
            while (true) {
                val wait = withContext(policy) {
                    refresh()
                    ledger.millisUntilReset()
                }
                delay(wait + MIDNIGHT_SLACK_MS)
            }
        }
    }

    private fun refresh() {
        _allowance.value = ledger.allowance(Entitlements.FREE)
        _inventory.value = items.state
    }

    private suspend fun <T> onPolicy(block: () -> T): T = withContext(policy) { block().also { refresh() } }

    override suspend fun consume(draftId: String): ConsumeResult = onPolicy { ledger.consume(draftId, Entitlements.FREE) }

    override suspend fun release(draftId: String) {
        onPolicy { ledger.release(draftId) }
    }

    override suspend fun spend(item: Item, useId: String): Boolean = onPolicy { items.spend(item, useId) }

    /** Preview's "Start canvas" past today's free one: the canvas a video would have given, kept in the inventory. */
    suspend fun grantCanvas() = onPolicy { ledger.grantReward() }

    /** The Inventory's "Get fills": the fills a video would have given. */
    suspend fun earnFills() = onPolicy { items.earn(Item.FILLS, Inventory.FILLS_PER_VIDEO) }

    /** T56's reward (Android's `Monetization.earnCanvasOnce`): one photo canvas for [earnId], once; VIP is never on here. */
    suspend fun earnCanvasOnce(earnId: String): Boolean = onPolicy { items.earnOnce(Item.PHOTO_CANVAS, 1, earnId) }

    private companion object {
        /** Past midnight before the refresh, so the new day has begun on every clock (Android's MIDNIGHT_SLACK_MS). */
        const val MIDNIGHT_SLACK_MS = 1_000L
    }
}

package com.brewingbytes.gemmory.app

import com.brewingbytes.gemmory.bundled.FirstGem
import com.brewingbytes.gemmory.bundled.TodaysPicks
import com.brewingbytes.gemmory.collections.CollectionBook
import com.brewingbytes.gemmory.collections.Settled
import com.brewingbytes.gemmory.play.CanvasSummary
import com.brewingbytes.gemmory.policy.Cover
import com.brewingbytes.gemmory.policy.ReminderCanvas
import com.brewingbytes.gemmory.policy.StreakState
import com.brewingbytes.gemmory.remote.RemotePicture
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.streak.StreakSnapshot
import com.brewingbytes.gemmory.streak.StreakSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * The services iOS doesn't have yet (T65 onward, gemmory-ios.md stages): each does what Android does with the feature
 * absent, so the core loop runs without it. Each goes when its stage brings the real one.
 */

/** No Today's picture until retention parity (Stage 4, T67). */
internal object NoTodaysPicks : TodaysPicks {
    override fun pick(started: Set<String>, vip: Boolean, listed: List<RemotePicture>, drops: Set<String>, isNew: (String) -> Boolean): String? = null

    override fun freeToday(): Set<String> = emptySet()

    override fun isFreeToday(ref: CanvasRef): Boolean = false

    override fun opened(ref: CanvasRef, vip: Boolean): FirstGem? = null
}

/** No collections until Stage 4 (T67). */
internal object NoCollections : CollectionBook {
    override suspend fun settle(pictures: List<CanvasSummary>): Settled = Settled.NONE

    override fun glintShown(id: String) = Unit
}

/** No streak until Stage 4 (T67): never played, so the gallery shows no chip. */
internal class NoStreak(today: () -> Long) : StreakSource {
    private val today = today

    override val snapshot: StateFlow<StreakSnapshot> = MutableStateFlow(StreakSnapshot(StreakState(), today(), Cover.NONE))

    override fun refresh(): StreakSnapshot = StreakSnapshot(StreakState(), today(), Cover.NONE)

    override fun nudgeShown(day: Long): Boolean = false
}

/**
 * The player's progress without the achievements ledger (Game Center, Stage 4) or share links (Stage 5): past the
 * starter only through a finished tile.
 */
internal object NoProgress : PlayerProgress {
    override val finishes: Int = 0

    override val landed: Boolean = false

    override val nudgeOn: Boolean = false

    override fun quickOpenable(started: List<ReminderCanvas>): List<String> = emptyList()
}

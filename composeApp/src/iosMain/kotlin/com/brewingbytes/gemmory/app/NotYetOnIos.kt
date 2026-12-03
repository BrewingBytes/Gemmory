package com.brewingbytes.gemmory.app

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntRect
import com.brewingbytes.gemmory.bundled.FirstGem
import com.brewingbytes.gemmory.bundled.TodaysPicks
import com.brewingbytes.gemmory.collections.CollectionBook
import com.brewingbytes.gemmory.collections.Settled
import com.brewingbytes.gemmory.completion.CompletionHooks
import com.brewingbytes.gemmory.completion.TimelapseShares
import com.brewingbytes.gemmory.converter.FaceCheck
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.photo.FaceFinder
import com.brewingbytes.gemmory.photo.PhotoDecoder
import com.brewingbytes.gemmory.play.CanvasSummary
import com.brewingbytes.gemmory.play.PlayHooks
import com.brewingbytes.gemmory.policy.Cover
import com.brewingbytes.gemmory.policy.FirstRunAsk
import com.brewingbytes.gemmory.policy.ReminderCanvas
import com.brewingbytes.gemmory.policy.StreakState
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.remote.RemotePicture
import com.brewingbytes.gemmory.remote.RemoteShelf
import com.brewingbytes.gemmory.share.EncodeCanceller
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.streak.StreakSnapshot
import com.brewingbytes.gemmory.streak.StreakSource
import com.brewingbytes.gemmory.timelapse.EncodeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * The services iOS doesn't have yet (T65 onward, gemmory-ios.md stages): each does what Android does with the feature
 * absent, so the core loop runs without it. Each goes when its stage brings the real one.
 */

/** No remote pictures until `RemoteSource` on NSURLSession (Stage 2, a later PR): the bundled shelf only. */
internal object NoRemoteShelf : RemoteShelf {
    override val updates: StateFlow<Int> = MutableStateFlow(0)

    override fun checkIfDue() = Unit

    override fun listed(): List<RemotePicture> = emptyList()

    override fun drops(): Set<String> = emptySet()

    override fun todaysDrops(): Set<String> = emptySet()

    override fun isNew(id: String): Boolean = false

    override fun tomorrowGrid(): ByteArray? = null

    override fun opened(id: String) = Unit
}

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

/**
 * The photo flow's image work until the iOS decoder (`CGImageSource`, Stage 2 PR 2): "New from photo" isn't offered
 * yet, so nothing calls it.
 */
internal object NoPhotos : PhotoDecoder {
    override fun decode(uri: String, maxEdgePx: Int): ImageBitmap? = null

    override fun crop(image: ImageBitmap, rect: IntRect): ImageBitmap = error("no photo decoder on iOS yet")

    override fun jpeg(image: ImageBitmap, quality: Int): ByteArray = error("no photo decoder on iOS yet")
}

/** Vision faces come with the decoder (Stage 2 PR 2). */
internal object NoFaces : FaceFinder {
    override fun warmUp() = Unit

    override suspend fun check(photo: ImageBitmap): FaceCheck = FaceCheck.NO_FACE
}

/** No share landing (Stage 5), first-run funnel (T56, with consent in a later Stage 2 PR) or streak day (Stage 4). */
internal object NoPlayHooks : PlayHooks {
    override fun takeSharedToast(ref: CanvasRef): String? = null

    override fun firstGem(nowMillis: Long): Long? = null

    override fun dayPlayed(): Boolean = false

    override fun finished(canvasKey: String) = Unit
}

/** No time-lapse until the iOS encoder (Core Image + AVAssetWriter, Stage 2 PR 3): nothing runs, nothing to cancel. */
internal object NoTimelapses : TimelapseShares, EncodeCanceller {
    private val idle = MutableStateFlow<EncodeState>(EncodeState.Idle)

    override fun state(ref: CanvasRef): StateFlow<EncodeState> = idle

    override fun share(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String, watermark: Boolean) = Unit

    override fun cancel(ref: CanvasRef) = Unit

    override fun acknowledge(ref: CanvasRef) = Unit

    override suspend fun takeKilledNotice(ref: CanvasRef): Boolean = false

    override suspend fun cancelAndClear(ref: CanvasRef) = Unit
}

/** No T56 funnel (it needs consent, a later Stage 2 PR), no completion reward (Stage 3) and no streak log (Stage 4). */
internal object NoCompletionHooks : CompletionHooks {
    override fun whereFoundDue(): Boolean = false

    override fun whereFoundOpen(): Boolean = false

    override fun whereFoundShown() = Unit

    override fun whereFoundAnswered(answer: WhereFoundAnswer): Boolean = false

    override fun whereFoundAsk(firstFinish: Boolean): FirstRunAsk = FirstRunAsk.No

    override suspend fun earnCanvasOnce(earnId: String): Boolean = false

    override fun finishDays(): List<Long> = emptyList()
}

/** No Share progress until the encoder (Stage 2 PR 3). */
internal object NoProgressShare : ProgressShareSession {
    override val sharingRef: CanvasRef? = null

    override fun share(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String) = Unit

    override fun clear() = Unit
}

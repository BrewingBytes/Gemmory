package com.brewingbytes.gemmory.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.brewingbytes.gemmory.completion.TimelapseShares
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.share.EncodeCanceller
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.timelapse.EncodeManager
import com.brewingbytes.gemmory.timelapse.EncodeState
import com.brewingbytes.gemmory.timelapse.IosEncodeRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The Swift shell's side of an encode in the background (design D4): the screen kept awake while one runs, and the
 * time iOS gives it there. On iOS 26 that's a continued processing task with the system's progress card ("Making your
 * video", the picture's title); before 26 a background task, so a short encode still finishes after the player leaves
 * and a long one stops when iOS ends the time. Calls come on the main thread.
 */
interface BackgroundEncodes {
    /** iOS 26 can run the encode on in the background with its progress card (the continued processing task). */
    fun continuesInBackground(): Boolean

    /**
     * Some encode started: keep the screen awake and ask iOS for background time, showing [title] and [subtitle] on
     * iOS 26's card. [onExpired]: the time ran out (or iOS took it back); [onCancelled]: the player cancelled on the card.
     */
    fun began(title: String, subtitle: String, onExpired: () -> Unit, onCancelled: () -> Unit)

    /** How far the running encodes are, 0 to 1, for the card. */
    fun progress(fraction: Double)

    /** No encode runs any more: the screen may sleep again, and the background time ends ([finished]: one made its video). */
    fun ended(finished: Boolean)
}

/** No Swift shell (the Kotlin tests, the spike): no awake screen, no background time. */
object NoBackgroundEncodes : BackgroundEncodes {
    override fun continuesInBackground() = false

    override fun began(title: String, subtitle: String, onExpired: () -> Unit, onCancelled: () -> Unit) = Unit

    override fun progress(fraction: Double) = Unit

    override fun ended(finished: Boolean) = Unit
}

/**
 * The time-lapse shares on iOS (Stage 2, T65): the shared [EncodeManager] with the Skia/AVAssetWriter backend, plus the
 * background around it (design D4, eng D4/D22). While any encode runs the shell keeps the screen awake and holds
 * background time; when that time runs out every running encode [EncodeManager.expire]s, so a finished share's
 * completion says once that the video stopped in the background, and a Cancel on iOS 26's card is a Cancel.
 */
class IosEncodes(
    val manager: EncodeManager<IosEncodeRequest>,
    private val background: BackgroundEncodes,
    /** The cropped photo of a photo canvas, read through the sealed store when the encode needs it; null without one. */
    private val sourceOf: (CanvasRef) -> (() -> ByteArray?)?,
    scope: CoroutineScope,
    private val title: () -> String,
) : TimelapseShares, EncodeCanceller {
    /** The canvases shared in this process, newest last: the card shows the last one's title and progress. */
    private val shared = LinkedHashMap<CanvasRef, String>()
    private var held = false

    init {
        scope.launch {
            manager.encoding.collect { running ->
                if (running && !held) {
                    held = true
                    background.began(title(), shared.values.lastOrNull().orEmpty(), onExpired = ::expireAll, onCancelled = ::cancelAll)
                } else if (!running && held) {
                    held = false
                    background.ended(finished = shared.keys.any { manager.state(it).value is EncodeState.Video })
                }
            }
        }
        scope.launch {
            manager.encoding.collectLatest { running ->
                if (!running) return@collectLatest
                val refs = shared.keys.toList()
                combine(refs.map { manager.state(it) }.ifEmpty { listOf(flowOf(EncodeState.Idle)) }) { states ->
                    val runs = states.filterIsInstance<EncodeState.Running>()
                    if (runs.isEmpty()) null else runs.sumOf { it.done }.toDouble() / runs.sumOf { it.total }.coerceAtLeast(1)
                }.map { it ?: 0.0 }.collect(background::progress)
            }
        }
    }

    /** The share of [ref]'s [log], with its cropped photo for the intro. */
    fun request(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String, watermark: Boolean) =
        IosEncodeRequest(ref, pattern, log, title, watermark, source = sourceOf(ref))

    fun share(request: IosEncodeRequest) {
        shared.remove(request.ref)
        shared[request.ref] = request.title
        manager.share(request)
    }

    override fun state(ref: CanvasRef): StateFlow<EncodeState> = manager.state(ref)

    override fun share(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String, watermark: Boolean) =
        share(request(ref, pattern, log, title, watermark))

    override fun cancel(ref: CanvasRef) = manager.cancel(ref)

    override fun acknowledge(ref: CanvasRef) = manager.acknowledge(ref)

    override suspend fun takeKilledNotice(ref: CanvasRef): Boolean = manager.takeKilledNotice(ref)

    override suspend fun cancelAndClear(ref: CanvasRef) = manager.cancelAndClear(ref)

    override fun onPlaced(ref: CanvasRef) = manager.onPlaced(ref)

    private fun expireAll() = shared.keys.forEach(manager::expire)

    private fun cancelAll() = shared.keys.forEach { if (manager.isRunning(it)) manager.cancel(it) }
}

/**
 * Share progress (#36) on iOS for the canvas or gallery screen that owns it, as Android's `ProgressSharing`: the same
 * time-lapse over the log so far, through the same encodes; VIP gets no watermark, decided at the tap.
 */
class IosProgressSharing(
    private val encodes: IosEncodes,
    private val vip: () -> Boolean,
    private val analytics: Analytics,
) : ProgressShareSession {
    override val sharingRef: CanvasRef? get() = request?.ref

    /** What the sheet on screen is for; null when nothing was shared from this screen. */
    var request by mutableStateOf<IosEncodeRequest?>(null)
        private set

    override fun share(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String) {
        val next = encodes.request(ref, pattern, log, title, watermark = !vip())
        request = next
        analytics.log(AnalyticsEvent.shareTapped(ref, pattern.width, pattern.height, progress = next.inProgress))
        encodes.share(next)
    }

    fun cancel() {
        request?.let { encodes.cancel(it.ref) }
    }

    /** The share sheet was opened for the result, or the player closed the message. */
    fun handled() {
        request?.let { encodes.acknowledge(it.ref) }
    }

    override fun clear() {
        request = null
    }

    fun tryAgain() {
        val last = request ?: return
        handled()
        share(last.ref, last.pattern, last.log, last.title)
    }
}

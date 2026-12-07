package com.brewingbytes.gemmory.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brewingbytes.gemmory.audio.HapticPatterns
import com.brewingbytes.gemmory.audio.IosHaptics
import com.brewingbytes.gemmory.audio.IosSounds
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.game.SoundCues
import com.brewingbytes.gemmory.render.decodeImage
import com.brewingbytes.gemmory.settings.AppSettings
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.share.ShareSheet
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import com.brewingbytes.gemmory.timelapse.EncodeState
import com.brewingbytes.gemmory.timelapse.IosEncodeRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import platform.CoreHaptics.CHHapticPatternPlayerProtocol
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import kotlin.random.Random
import kotlin.time.TimeSource

/**
 * The iOS shell's slots (iOS Stage 2). Haptics follow the design system's iOS table on the nearest UIKit generators.
 * The share sheet is the system's ([IosShareSheet], design D5), and the Share progress host draws the shared sheet over
 * [IosEncodes] with iOS's background copy (design D4). Sounds and the Core Haptics patterns are [IosFeedback]'s. The
 * canvas always draws the shared renderer (no R10-8 legacy switch on iOS).
 */
class IosShellUi(
    private val sheet: IosShareSheet,
    private val background: BackgroundEncodes,
    reporter: NonFatalReporter,
) : ShellUi {
    /** The placing sounds and the haptic engine, one of each for the app (the screens' feedback shares them). */
    private val sounds by lazy { IosSounds(reporter) }
    private val haptics by lazy { IosHaptics() }

    /**
     * Design D4: "Keep Gemmory open until it's done." where the encode can't go on in the background (before iOS 26),
     * the stopped-in-the-background notice, and a video finished while away waits for "Share video".
     */
    override val encodeCopy: EncodeCopy
        get() = EncodeCopy(
            makingLine = if (background.continuesInBackground()) "share_making_line" else "share_keep_open",
            stoppedNotice = "completion_stopped_background",
            readyOnReturn = true,
        )

    @Composable
    override fun ProgressShareHost(session: ProgressShareSession, returnFocusTo: String?) {
        // The sessions this shell makes are its own (`IosServices.progressSharing`).
        val sharing = session as? IosProgressSharing ?: return
        val request = sharing.request ?: return
        val graph = LocalAppGraph.current
        val encode by remember(request.ref) { graph.timelapses.state(request.ref) }.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var ready by remember(request) { mutableStateOf(false) }
        LaunchedEffect(encode) {
            val video = encode as? EncodeState.Video
            if (video == null) {
                ready = false
                return@LaunchedEffect
            }
            // Finished while the app was in the background: it waits for "Share video" (design D4).
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                ready = true
                return@LaunchedEffect
            }
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            sheet.open(video.path, null, request.title, ShareReport.of(request))
            sharing.handled()
        }
        val picture = encode is EncodeState.Picture
        val thumbs by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, request, picture) {
            value = if (picture) withContext(Dispatchers.Default) { thumbs(graph, request) } else null
        }
        ShareSheet(
            state = encode,
            before = thumbs?.first,
            after = thumbs?.second,
            aspect = request.pattern.width / request.pattern.height.toFloat(),
            onCancel = sharing::cancel,
            onSharePicture = {
                (encode as? EncodeState.Picture)?.let { sheet.open(it.path, null, request.title, ShareReport.of(request)) }
                sharing.handled()
            },
            onTryAgain = sharing::tryAgain,
            onClose = sharing::handled,
            returnFocusTo = returnFocusTo,
            progress = true,
            makingLine = encodeCopy.makingLine,
            ready = ready,
            onShareVideo = {
                (encode as? EncodeState.Video)?.let { sheet.open(it.path, null, request.title, ShareReport.of(request)) }
                sharing.handled()
            },
        )
    }

    @Composable
    override fun rememberFinishedShare(): FinishedShare = remember {
        FinishedShare { finished, result ->
            when (result) {
                is EncodeState.Video -> sheet.open(result.path, result.feedPath, finished.title, ShareReport.of(finished))
                is EncodeState.Picture -> sheet.open(result.path, null, finished.title, ShareReport.of(finished))
                else -> Unit
            }
        }
    }

    @Composable
    override fun rememberFeedback(): ScreenFeedback {
        val settings = LocalAppGraph.current.settings
        val feedback = remember { IosFeedback(settings, sounds, haptics) }
        DisposableEffect(feedback) { onDispose { feedback.release() } }
        return feedback
    }

    @Composable
    override fun rememberLegacyCanvas(pattern: Pattern, mystery: Boolean): LegacyCanvas? = null

    /** The fallback sheet's "Before" (the cropped photo or the empty tint grid) and "So far" (the canvas as shared). */
    private fun thumbs(graph: AppGraph, request: IosEncodeRequest): Pair<ImageBitmap, ImageBitmap> {
        val pattern = request.pattern
        val cellPx = (720 / pattern.width).coerceIn(4, 24)
        val placed = BooleanArray(pattern.cells.size).also { for (cell in request.log) it[cell] = true }
        val now = graph.renderGems(pattern, cellPx) { placed[it] }
        val photo = request.source?.invoke()?.let(::decodeImage)?.let { decoded ->
            if (decoded.width == now.width && decoded.height == now.height) {
                decoded
            } else {
                ImageBitmap(now.width, now.height).also { Canvas(it).drawImageRect(decoded, dstSize = IntSize(now.width, now.height), paint = Paint()) }
            }
        }
        return (photo ?: graph.renderGems(pattern, cellPx) { false }) to now
    }
}

/**
 * Haptics and sounds for one screen (design system, Haptics and sound, and → iOS → Haptics), each following its Settings
 * toggle at the moment it plays. The gem a `.light` impact, at most one per 40 ms like Android's tick; a wrong color
 * `.soft` and lighter than the gem; a color done and a milestone a `.success` notification; the batch sweep, the finish
 * crescendo and the soft finish Core Haptics patterns of Android's shapes ([HapticPatterns]). Which take plays, and at
 * what pitch, comes from the shared [SoundCues], as on Android. iPads without a haptic engine play no haptics, as UIKit
 * and Core Haptics do on their own.
 */
private class IosFeedback(private val settings: AppSettings, private val sounds: IosSounds, private val haptics: IosHaptics) : ScreenFeedback {
    private val tick = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight).apply { prepare() }
    private val soft = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft)
    private val notify = UINotificationFeedbackGenerator()
    private val cues = SoundCues(Random.Default) { settings.sound.value }
    private val clock = TimeSource.Monotonic.markNow()
    private var lastTickMs = -TICK_THROTTLE_MS

    /** The finish crescendo while it may still be rising, so the chime doesn't add the soft finish on its peak. */
    private var crescendo: CHHapticPatternPlayerProtocol? = null

    private val on: Boolean get() = settings.haptics.value

    override fun gemPlaced(drag: Boolean) {
        val now = clock.elapsedNow().inWholeMilliseconds
        if (now - lastTickMs >= TICK_THROTTLE_MS) {
            lastTickMs = now
            if (on) tick.impactOccurred()
        }
        sounds.play(cues.placed(drag))
    }

    override fun milestone() {
        if (on) notify.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        sounds.play(cues.milestone())
    }

    /** Ticks every 60 ms swelling from 0.3 to 0.6; one light tick where the pattern can't play (Android's fallback). */
    override fun sweep(durationMs: Int) {
        if (!on) return
        if (haptics.play(HapticPatterns.sweep(durationMs)) == null) tick.impactOccurred()
    }

    override fun sweepClick(step: Int) = sounds.play(cues.batchClick(step))

    override fun wrongColor() {
        if (on) soft.impactOccurredWithIntensity(WRONG_INTENSITY)
    }

    override fun colorFinished() {
        if (on) notify.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        sounds.play(cues.colorDone())
    }

    override fun crescendo() {
        crescendo = if (on) haptics.play(HapticPatterns.crescendo()) else null
    }

    /** The chime with its fifth and octave, and the 400 ms soft buzz unless the [crescendo] is peaking on it. */
    override fun pictureFinished() {
        sounds.play(cues.finish())
        if (crescendo != null) {
            crescendo = null
            return
        }
        if (on && haptics.play(HapticPatterns.softFinish()) == null) soft.impactOccurred()
    }

    /** Also stops a crescendo still rising when the completion screen is left mid-sequence. */
    fun release() {
        crescendo?.let(haptics::stop)
        crescendo = null
    }

    private companion object {
        const val TICK_THROTTLE_MS = 40L

        /** Lighter than the gem's full `.light` impact. */
        const val WRONG_INTENSITY = 0.5
    }
}

package com.brewingbytes.gemmory.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.settings.AppSettings
import com.brewingbytes.gemmory.share.ProgressShareSession
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import kotlin.time.TimeSource

/**
 * The iOS shell's slots (iOS Stage 2). Haptics follow the design system's iOS table on the nearest UIKit generators.
 * Still to come in Stage 2: the share sheet and the Share progress host with the encoder (PR 3), and the sounds and
 * the Core Haptics patterns of a tool's batch and the finish crescendo with the audio session. The canvas always draws
 * the shared renderer (no R10-8 legacy switch on iOS).
 */
object IosShellUi : ShellUi {
    @Composable
    override fun ProgressShareHost(session: ProgressShareSession, returnFocusTo: String?) = Unit

    @Composable
    override fun rememberFinishedShare(): FinishedShare = remember { FinishedShare { _, _ -> } }

    @Composable
    override fun rememberFeedback(): ScreenFeedback {
        val settings = LocalAppGraph.current.settings
        return remember { IosFeedback(settings) }
    }

    @Composable
    override fun rememberLegacyCanvas(pattern: Pattern, mystery: Boolean): LegacyCanvas? = null
}

/**
 * Haptics (design system → iOS → Haptics): the gem a `.light` impact, at most one per 40 ms like Android's tick; a
 * wrong color `.soft` and lighter than the gem; a color done and a milestone a `.success` notification. iPads without a
 * haptic engine play nothing, as UIKit does on its own.
 */
private class IosFeedback(private val settings: AppSettings) : ScreenFeedback {
    private val tick = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight).apply { prepare() }
    private val soft = UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft)
    private val notify = UINotificationFeedbackGenerator()
    private val clock = TimeSource.Monotonic.markNow()
    private var lastTickMs = -TICK_THROTTLE_MS

    private val on: Boolean get() = settings.haptics.value

    override fun gemPlaced(drag: Boolean) {
        val now = clock.elapsedNow().inWholeMilliseconds
        if (now - lastTickMs < TICK_THROTTLE_MS) return
        lastTickMs = now
        if (on) tick.impactOccurred()
    }

    override fun milestone() {
        if (on) notify.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }

    /** One light tick until the Core Haptics sweep (ticks every 60 ms, swelling) comes with the audio PR. */
    override fun sweep(durationMs: Int) {
        if (on) tick.impactOccurred()
    }

    override fun sweepClick(step: Int) = Unit

    override fun wrongColor() {
        if (on) soft.impactOccurredWithIntensity(WRONG_INTENSITY)
    }

    override fun colorFinished() = milestone()

    /** Nothing until the Core Haptics crescendo; [pictureFinished] gives the soft finish meanwhile. */
    override fun crescendo() = Unit

    /** The soft finish haptic (Android's 400 ms soft vibration). */
    override fun pictureFinished() {
        if (on) soft.impactOccurred()
    }

    private companion object {
        const val TICK_THROTTLE_MS = 40L

        /** Lighter than the gem's full `.light` impact. */
        const val WRONG_INTENSITY = 0.5
    }
}

package com.brewingbytes.gemmory.audio

import com.brewingbytes.gemmory.game.FinishCelebration
import com.brewingbytes.gemmory.game.Sweep
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreHaptics.CHHapticDynamicParameterIDHapticIntensityControl
import platform.CoreHaptics.CHHapticEngine
import platform.CoreHaptics.CHHapticEvent
import platform.CoreHaptics.CHHapticEventParameter
import platform.CoreHaptics.CHHapticEventParameterIDHapticIntensity
import platform.CoreHaptics.CHHapticEventParameterIDHapticSharpness
import platform.CoreHaptics.CHHapticEventTypeHapticContinuous
import platform.CoreHaptics.CHHapticEventTypeHapticTransient
import platform.CoreHaptics.CHHapticParameterCurve
import platform.CoreHaptics.CHHapticParameterCurveControlPoint
import platform.CoreHaptics.CHHapticPattern
import platform.CoreHaptics.CHHapticPatternPlayerProtocol

/**
 * One haptic in a Core Haptics pattern: a tap at [at] seconds, or with a [duration] a continuous buzz whose intensity
 * follows [fall] (seconds from its start to a multiple of [intensity]) when there is one.
 */
internal data class HapticHit(
    val at: Double,
    val intensity: Float,
    val sharpness: Float,
    val duration: Double = 0.0,
    val fall: List<Pair<Double, Float>> = emptyList(),
)

/**
 * Android's vibration compositions as Core Haptics patterns of the same shape (design system → iOS → Haptics, F13):
 * the same timing and swell from the shared [Sweep] and [FinishCelebration] tables. `PRIMITIVE_TICK` is a light, crisp
 * tap; `PRIMITIVE_CLICK` a full one; `QUICK_FALL` a short buzz dying away.
 */
internal object HapticPatterns {
    private const val TICK_SHARPNESS = 0.5f
    private const val CLICK_SHARPNESS = 0.7f
    private const val SOFT_SHARPNESS = 0.1f

    /** A tool's batch (#20) over [durationMs]: a tick every 60 ms, swelling from 0.3 to 0.6. */
    fun sweep(durationMs: Int): List<HapticHit> = ticks(Sweep.hapticTicks(durationMs))

    /**
     * The finish (#57): 18 ticks that speed up and swell across the 2.4 s sweep, then a full tap on the chime and a buzz
     * that holds 60 ms and falls away over 400 ms (Android's waveform fallback, the closest iOS has to `QUICK_FALL`).
     */
    fun crescendo(): List<HapticHit> {
        val ticks = ticks(FinishCelebration.crescendoTicks())
        val peak = FinishCelebration.SWEEP_MS / 1000.0
        return ticks + HapticHit(peak, 1f, CLICK_SHARPNESS) +
            HapticHit(peak, 0.6f, TICK_SHARPNESS, duration = 0.46, fall = listOf(0.0 to 1f, 0.06 to 1f, 0.46 to 0f))
    }

    /** The finish under reduced motion, or where the crescendo didn't play: one 400 ms soft buzz. */
    fun softFinish(): List<HapticHit> = listOf(HapticHit(0.0, 0.35f, SOFT_SHARPNESS, duration = 0.4))

    /** Android's composition delays are gaps from the tick before; Core Haptics wants times from the start. */
    private fun ticks(ticks: List<FinishCelebration.Tick>): List<HapticHit> {
        var ms = 0
        return ticks.map {
            ms += it.delayMs
            HapticHit(ms / 1000.0, it.scale, TICK_SHARPNESS)
        }
    }
}

/**
 * Core Haptics for the patterns UIKit's generators can't play (the batch sweep and the finish crescendo), one engine for
 * the app. A phone without a haptic engine (most iPads, the simulator) has none, and nothing plays, as on Android
 * without a vibrator. Core Haptics follows the System Haptics setting on its own. Main thread only.
 */
@OptIn(ExperimentalForeignApi::class)
class IosHaptics {
    private val engine: CHHapticEngine? =
        if (CHHapticEngine.capabilitiesForHardware().supportsHaptics) {
            CHHapticEngine(andReturnError = null).apply {
                playsHapticsOnly = true
                // Off when idle, and back on when a pattern starts; iOS also stops it in the background.
                autoShutdownEnabled = true
                resetHandler = { startAndReturnError(null) }
            }
        } else {
            null
        }

    /** This phone can play the patterns. */
    val available: Boolean get() = engine != null

    /** Starts [hits]; null when there's no engine or the pattern couldn't start. */
    internal fun play(hits: List<HapticHit>): CHHapticPatternPlayerProtocol? {
        val engine = engine ?: return null
        if (!engine.startAndReturnError(null)) return null
        val events = hits.map { hit ->
            val parameters = listOf(
                CHHapticEventParameter(CHHapticEventParameterIDHapticIntensity, hit.intensity),
                CHHapticEventParameter(CHHapticEventParameterIDHapticSharpness, hit.sharpness),
            )
            if (hit.duration > 0) {
                CHHapticEvent(CHHapticEventTypeHapticContinuous, parameters, hit.at, hit.duration)
            } else {
                CHHapticEvent(CHHapticEventTypeHapticTransient, parameters, hit.at)
            }
        }
        val curves = hits.filter { it.fall.isNotEmpty() }.map { hit ->
            CHHapticParameterCurve(
                CHHapticDynamicParameterIDHapticIntensityControl,
                hit.fall.map { (time, value) -> CHHapticParameterCurveControlPoint(time, value) },
                hit.at,
            )
        }
        val pattern = CHHapticPattern(events = events, parameterCurves = curves, error = null)
        val player = engine.createPlayerWithPattern(pattern, error = null) ?: return null
        return player.takeIf { it.startAtTime(0.0, error = null) }
    }

    /** Stops a [play]er still running (a screen left mid-crescendo). */
    internal fun stop(player: CHHapticPatternPlayerProtocol) {
        player.stopAtTime(0.0, error = null)
    }
}

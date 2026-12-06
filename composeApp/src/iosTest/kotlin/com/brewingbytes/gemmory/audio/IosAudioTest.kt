package com.brewingbytes.gemmory.audio

import com.brewingbytes.gemmory.game.FinishCelebration
import com.brewingbytes.gemmory.game.SoundCues
import com.brewingbytes.gemmory.game.Sweep
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The iOS sounds, music and haptic patterns (T65; design system, Haptics and sound, and → iOS → Haptics and Audio). */
class IosAudioTest {
    /** Every take reads into memory from the bundle; with no audio route in the test process the cues are dropped quietly. */
    @Test
    fun everySoundTakeLoadsFromTheBundle() {
        val reported = mutableListOf<Throwable>()
        IosAudioSession.activate()
        val sounds = IosSounds(NonFatalReporter { reported += it })
        val cues = SoundCues(Random(3)) { true }
        // Every event and pitch path, more cues than voices, so a voice is taken over mid-sound.
        repeat(8) { sounds.play(cues.placed(drag = it % 2 == 0)) }
        repeat(5) { sounds.play(cues.batchClick(it)) }
        sounds.play(cues.colorDone())
        sounds.play(cues.milestone())
        sounds.play(cues.finish())
        assertEquals(emptyList(), reported.map { it.message })
    }

    /**
     * Each track opens from the bundle and AVAudioPlayer reads its length (the shortest, Heavenly Loop, is 34 s). The
     * test process has no audio route, so playing is checked in the app on the simulator, not here.
     */
    @Test
    fun everyMusicTrackOpens() {
        val output = AvMusicOutput(MusicFiles.TRACKS.map { it.first }, onEnded = {}, onError = {}, onFocus = {})
        for (track in MusicFiles.TRACKS.indices) assertTrue(output.open(track).duration > 30.0, "track $track")
    }

    @Test
    fun theSweepTicksEvery60msSwellingFrom03To06() {
        val hits = HapticPatterns.sweep(480)
        assertEquals(480 / Sweep.TICK_GAP_MS + 1, hits.size)
        hits.forEachIndexed { i, hit -> assertClose(i * Sweep.TICK_GAP_MS / 1000.0, hit.at) }
        assertClose(0.3, hits.first().intensity.toDouble())
        assertClose(0.6, hits.last().intensity.toDouble())
        assertTrue(hits.all { it.duration == 0.0 }, "taps only")
    }

    @Test
    fun theCrescendoSpeedsUpAndSwellsAcrossTheSweepThenPeaksOnTheChime() {
        val hits = HapticPatterns.crescendo()
        val ticks = hits.take(FinishCelebration.MAX_TICKS)
        val gaps = ticks.zipWithNext { a, b -> b.at - a.at }
        assertTrue(gaps.first() > gaps.last(), "speeds up: $gaps")
        assertTrue(ticks.zipWithNext().all { (a, b) -> b.intensity >= a.intensity }, "swells")
        val peak = FinishCelebration.SWEEP_MS / 1000.0
        assertClose(peak, ticks.last().at)
        val (click, fall) = hits.drop(FinishCelebration.MAX_TICKS)
        assertClose(peak, click.at)
        assertEquals(1f, click.intensity)
        assertTrue(fall.duration > 0 && fall.fall.last().second == 0f, "a buzz that dies away")
    }

    @Test
    fun theSoftFinishIsOne400msBuzz() {
        val hit = HapticPatterns.softFinish().single()
        assertClose(0.4, hit.duration)
        assertTrue(hit.intensity < 0.5f)
    }

    private fun assertClose(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 1e-3, "expected $expected, was $actual")
}

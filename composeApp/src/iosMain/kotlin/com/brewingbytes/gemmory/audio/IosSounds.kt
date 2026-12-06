package com.brewingbytes.gemmory.audio

import com.brewingbytes.gemmory.compose.res.Res
import com.brewingbytes.gemmory.game.SoundCue
import com.brewingbytes.gemmory.game.SoundCues
import com.brewingbytes.gemmory.game.SoundEvent
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.cinterop.ExperimentalForeignApi
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeBufferInterrupts
import platform.AVFAudio.AVAudioUnitVarispeed
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL

/**
 * The placing sounds on iOS (T65; design system, Haptics and sound): Android's `SoundPool` as an `AVAudioEngine` with
 * [VOICES] player nodes, each through a varispeed unit, so a cue's rate moves its pitch as `SoundPool`'s does. A cue
 * takes the next voice in turn, cutting off what that voice still played (the oldest of six). The takes are the shared
 * WAVs ([SoundCues.file]), read into memory once. The engine starts on the first cue and again after iOS stopped it (an
 * interruption, a route change, the background); a cue it can't start for is dropped. Main thread only.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalResourceApi::class)
class IosSounds(private val reporter: NonFatalReporter) {
    private val engine = AVAudioEngine()
    private var next = 0

    /** Every take of every event, or null when one can't be read (reported once; nothing plays). */
    private val takes: Map<SoundEvent, List<AVAudioPCMBuffer>>? = try {
        SoundEvent.entries.associateWith { event -> List(event.takes) { read(SoundCues.file(event, it)) } }
    } catch (e: IllegalStateException) {
        reporter.report(e)
        null
    }

    private val voices: List<Pair<AVAudioPlayerNode, AVAudioUnitVarispeed>> = takes?.let { all ->
        // tools/make_sounds.py writes every take in one format (SoundFilesTest), so one connection format serves all.
        val format = all.getValue(SoundEvent.PLACE).first().format
        List(VOICES) {
            val node = AVAudioPlayerNode()
            val pitch = AVAudioUnitVarispeed()
            engine.attachNode(node)
            engine.attachNode(pitch)
            engine.connect(node, to = pitch, format = format)
            engine.connect(pitch, to = engine.mainMixerNode, format = format)
            node to pitch
        }
    }.orEmpty()

    init {
        if (voices.isNotEmpty()) engine.prepare()
    }

    /** Plays [cues] ([SoundCues] has already left them out while Sound is off). */
    fun play(cues: List<SoundCue>) {
        val takes = takes ?: return
        if (cues.isEmpty() || !running()) return
        for (cue in cues) {
            val (node, pitch) = voices[next]
            next = (next + 1) % voices.size
            pitch.rate = cue.rate
            node.volume = cue.volume
            node.scheduleBuffer(takes.getValue(cue.event)[cue.take], atTime = null, options = AVAudioPlayerNodeBufferInterrupts, completionHandler = null)
            node.play()
        }
    }

    private fun running(): Boolean = engine.running || engine.startAndReturnError(null)

    private fun read(path: String): AVAudioPCMBuffer {
        val url = NSURL.URLWithString(Res.getUri("files/$path")) ?: error("no uri for $path")
        // AVAudioFile's initializer fails with nil for a missing file; a packaging bug is reported, not a crash.
        check(url.path?.let(NSFileManager.defaultManager::fileExistsAtPath) == true) { "$path isn't in the app bundle" }
        val file = AVAudioFile(forReading = url, error = null)
        val buffer = AVAudioPCMBuffer(pCMFormat = file.processingFormat, frameCapacity = file.length.toUInt())
        check(file.readIntoBuffer(buffer, error = null)) { "$path couldn't be read" }
        return buffer
    }

    private companion object {
        /** Android's `MAX_STREAMS`: the finish's three layers ring for ~1.8 s, with room for clicks over them. */
        const val VOICES = 6
    }
}
